<?php

namespace App\Services;

use App\Models\User;
use App\Support\ApiError;

// Profile picture for any logged-in role. Only jpeg/png/webp (checked by file content, never by
// the client's name or mime), max 2 MB and 3000x3000. When PHP's GD is available the image is
// re-encoded as a 256x256 PNG (square crop), which also strips EXIF/location data and any
// embedded junk. Files live outside the web root and are served through an authenticated route.
class Avatar
{
    public const MAX_BYTES = 2 * 1024 * 1024;
    private const MAX_DIM = 3000;
    private const SIZE = 256;
    private const STORED_RE = '/\A[a-f0-9]{32}\.(png|jpg|webp)\z/';
    private const MIME = ['png' => 'image/png', 'jpg' => 'image/jpeg', 'webp' => 'image/webp'];

    private string $dir;

    public function __construct()
    {
        $this->dir = rtrim(config('redfish.storage_dir'), '/\\').DIRECTORY_SEPARATOR.'avatars';
        if (! is_dir($this->dir)) {
            @mkdir($this->dir, 0750, true);
        }
    }

    public function set(User $user, mixed $upload): void
    {
        if (! $upload instanceof \Illuminate\Http\UploadedFile || ! $upload->isValid()) {
            throw ApiError::validation('No image received', ['avatar' => 'is required']);
        }
        $size = (int) $upload->getSize();
        if ($size === 0) {
            throw ApiError::validation('The image is empty', ['avatar' => 'is empty']);
        }
        if ($size > self::MAX_BYTES) {
            throw new ApiError(413, 'file_too_large', 'Image is larger than 2 MB');
        }

        $info = @getimagesize($upload->getRealPath());
        $ext = match ($info[2] ?? null) {
            IMAGETYPE_JPEG => 'jpg', IMAGETYPE_PNG => 'png', IMAGETYPE_WEBP => 'webp', default => null,
        };
        if ($ext === null) {
            throw ApiError::validation('Use a JPG, PNG or WEBP image', ['avatar' => 'must be a JPG, PNG or WEBP image']);
        }
        if ($info[0] > self::MAX_DIM || $info[1] > self::MAX_DIM) {
            throw ApiError::validation('Image is too large', ['avatar' => 'must be at most '.self::MAX_DIM.'x'.self::MAX_DIM.' pixels']);
        }

        $stored = bin2hex(random_bytes(16));
        $bytes = $this->reencode($upload->getRealPath());
        if ($bytes !== null) {
            $ext = 'png';
        }
        $stored .= '.'.$ext;
        $dest = $this->pathFor($stored);
        $ok = $bytes !== null ? @file_put_contents($dest, $bytes) !== false : @copy($upload->getRealPath(), $dest);
        if (! $ok) {
            throw new ApiError(500, 'internal_error', 'Could not store the image');
        }
        @chmod($dest, 0640);

        $old = $user->avatar;
        try {
            $user->update(['avatar' => $stored]);
        } catch (\Throwable $e) {
            @unlink($dest);
            throw $e;
        }
        $this->unlinkStored($old);
    }

    public function remove(User $user): void
    {
        $old = $user->avatar;
        $user->update(['avatar' => null]);
        $this->unlinkStored($old);
    }

    // Used when a user is deleted.
    public function purge(?string $stored): void
    {
        $this->unlinkStored($stored);
    }

    // [absolute_path, mime]
    public function file(User $user): array
    {
        $stored = (string) $user->avatar;
        $path = $this->pathFor($stored);
        if ($stored === '' || ! is_file($path)) {
            throw ApiError::notFound('No avatar');
        }

        return [$path, self::MIME[pathinfo($stored, PATHINFO_EXTENSION)] ?? 'application/octet-stream'];
    }

    // Square-crops and resizes to 256x256 PNG (keeps transparency). Null if GD can't do it.
    private function reencode(string $path): ?string
    {
        if (! function_exists('imagecreatefromstring') || ! function_exists('imagepng')) {
            return null;
        }
        $src = @imagecreatefromstring((string) @file_get_contents($path));
        if (! $src) {
            return null;
        }
        $w = imagesx($src);
        $h = imagesy($src);
        $side = min($w, $h);
        $dst = imagecreatetruecolor(self::SIZE, self::SIZE);
        imagealphablending($dst, false);
        imagesavealpha($dst, true);
        imagefill($dst, 0, 0, imagecolorallocatealpha($dst, 0, 0, 0, 127));
        imagecopyresampled($dst, $src, 0, 0, intdiv($w - $side, 2), intdiv($h - $side, 2), self::SIZE, self::SIZE, $side, $side);
        ob_start();
        imagepng($dst, null, 6);
        $out = ob_get_clean();
        imagedestroy($src);
        imagedestroy($dst);

        return $out === false || $out === '' ? null : $out;
    }

    private function unlinkStored(?string $stored): void
    {
        if ($stored && preg_match(self::STORED_RE, $stored)) {
            $p = $this->dir.DIRECTORY_SEPARATOR.$stored;
            if (is_file($p)) {
                @unlink($p);
            }
        }
    }

    private function pathFor(string $stored): string
    {
        if (! preg_match(self::STORED_RE, $stored)) {
            return $this->dir.DIRECTORY_SEPARATOR.'-none-';
        }

        return $this->dir.DIRECTORY_SEPARATOR.$stored;
    }
}
