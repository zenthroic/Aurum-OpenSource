<?php

namespace App\Services;

use App\Support\ApiError;
use App\Support\Util;
use Illuminate\Http\UploadedFile;
use Illuminate\Support\Facades\DB;

// Owner-only: current app version and how the update is delivered.
// Version: 1-6 dot-separated numbers (2, 1.5, 1.2.3, 1.2.3.4 ...). Missing parts count as 0, so 1.2 == 1.2.0.
// Rule: a HIGHER version needs an update source, either:
//   - mode "link":   an http(s) URL, or
//   - mode "upload": an .apk uploaded here (served publicly at /update/download).
// An equal/lower version needs neither and keeps the existing update source.
class UpdateManagement
{
    private const DEFAULT_VERSION = '1.0.0';
    public const VERSION_RE = '/\A\d{1,6}(?:\.\d{1,6}){0,5}\z/';
    private const MAX_LINK = 2048;
    private const APK_FILE = 'app.apk';

    public function show(): array
    {
        $link = Settings::get('update_link', '');
        $mode = Settings::get('update_mode') ?: ($link !== '' ? 'link' : null);
        $apk = null;
        if ($mode === 'upload' && is_file($this->apkPath())) {
            $apk = [
                'name' => Settings::get('update_apk_name', 'app.apk'),
                'size' => (int) Settings::get('update_apk_size', '0'),
            ];
        }

        return ['version' => $this->current(), 'update_link' => $link, 'mode' => $mode, 'apk' => $apk];
    }

    // $apk: uploaded .apk (upload mode), $origin: scheme://host used to build the public APK link.
    public function update(array $p, mixed $apk = null, string $origin = ''): array
    {
        $version = $p['version'] ?? null;
        if (is_string($version)) {
            $version = trim($version);
        }
        $link = $p['update_link'] ?? null;
        $link = is_string($link) ? trim($link) : '';

        $errors = [];
        if (! is_string($version) || $version === '') {
            $errors['version'] = 'is required';
        } elseif (! preg_match(self::VERSION_RE, $version)) {
            $errors['version'] = 'must be numbers separated by dots, like 2, 1.5 or 1.2.3';
        }
        if ($errors) {
            throw ApiError::validation('Please fix the highlighted fields', $errors);
        }

        $hasApk = $apk instanceof UploadedFile;
        $newer = $this->compare($version, $this->current()) > 0;

        if ($newer && ! $hasApk && $link === '') {
            throw ApiError::validation('Please fix the highlighted fields', [
                'update_link' => 'or an APK is required when the version is higher than the current one',
            ]);
        }

        if ($hasApk) {
            $meta = $this->storeApk($apk);
        } elseif ($link !== '') {
            $this->validateLink($link);
        }

        Settings::set('app_version', $version);

        if ($hasApk) {
            Settings::set('update_mode', 'upload');
            Settings::set('update_apk_name', $meta['name']);
            Settings::set('update_apk_size', $meta['size']);
            Settings::set('update_link', rtrim($origin, '/').'/update/download?v='.rawurlencode($version));
        } elseif ($link !== '') {
            Settings::set('update_mode', 'link');
            Settings::set('update_link', $link);
            $this->deleteApk();
        }
        // Equal/lower version with nothing provided keeps the existing update source.

        return $this->show();
    }

    // Public download of the uploaded APK. Returns [absolute_path, download_name].
    public function apk(): array
    {
        if (Settings::get('update_mode') !== 'upload' || ! is_file($this->apkPath())) {
            throw ApiError::notFound('No update file');
        }

        return [$this->apkPath(), Settings::get('update_apk_name', 'app.apk')];
    }

    // Numeric compare, missing parts count as 0 ("1.2" == "1.2.0"). Returns -1, 0 or 1.
    public function compare(string $a, string $b): int
    {
        $x = array_map('intval', explode('.', $a));
        $y = array_map('intval', explode('.', $b));
        $n = max(count($x), count($y));
        for ($i = 0; $i < $n; $i++) {
            $d = ($x[$i] ?? 0) <=> ($y[$i] ?? 0);
            if ($d !== 0) {
                return $d;
            }
        }

        return 0;
    }

    public function current(): string
    {
        return Settings::get('app_version', self::DEFAULT_VERSION);
    }

    private function validateLink(string $link): void
    {
        $msg = null;
        if (strlen($link) > self::MAX_LINK) {
            $msg = 'is too long';
        } else {
            $u = parse_url($link);
            if (! is_array($u) || ! in_array(strtolower($u['scheme'] ?? ''), ['http', 'https'], true) || empty($u['host'])) {
                $msg = 'must be a valid http(s) URL';
            }
        }
        if ($msg) {
            throw ApiError::validation('Please fix the highlighted fields', ['update_link' => $msg]);
        }
    }

    private function storeApk(UploadedFile $f): array
    {
        if (! $f->isValid()) {
            throw ApiError::validation('No file received', ['apk' => 'is required']);
        }
        $size = (int) $f->getSize();
        if ($size === 0) {
            throw ApiError::validation('The file is empty', ['apk' => 'is empty']);
        }
        if ($size > config('redfish.max_file_size')) {
            throw new ApiError(413, 'file_too_large', 'File is larger than 100 MB');
        }

        $name = Util::sanitizeName($f->getClientOriginalName());
        if ($name === null || strtolower(pathinfo($name, PATHINFO_EXTENSION)) !== 'apk') {
            throw ApiError::validation('Please fix the highlighted fields', ['apk' => 'must be an .apk file']);
        }
        // An APK is a ZIP archive: it must start with "PK\x03\x04".
        $h = @fopen($f->getRealPath(), 'rb');
        $magic = $h ? fread($h, 4) : '';
        if ($h) {
            fclose($h);
        }
        if ($magic !== "PK\x03\x04") {
            throw ApiError::validation('Please fix the highlighted fields', ['apk' => 'is not a valid APK file']);
        }

        $dir = dirname($this->apkPath());
        if (! is_dir($dir)) {
            @mkdir($dir, 0750, true);
        }
        $tmp = $dir.DIRECTORY_SEPARATOR.'.upload-'.bin2hex(random_bytes(8));
        if (! @copy($f->getRealPath(), $tmp)) {
            throw new ApiError(500, 'internal_error', 'Could not store the file');
        }
        @chmod($tmp, 0640);
        if (! @rename($tmp, $this->apkPath())) {
            @unlink($tmp);
            throw new ApiError(500, 'internal_error', 'Could not store the file');
        }

        return ['name' => $name, 'size' => $size];
    }

    private function deleteApk(): void
    {
        if (is_file($this->apkPath())) {
            @unlink($this->apkPath());
        }
        DB::table('settings')->whereIn('key', ['update_apk_name', 'update_apk_size'])->delete();
    }

    private function apkPath(): string
    {
        return rtrim(config('redfish.storage_dir'), '/\\').DIRECTORY_SEPARATOR.'update'.DIRECTORY_SEPARATOR.self::APK_FILE;
    }
}
