<?php

namespace App\Support;

use Carbon\CarbonInterface;

class Util
{
    public static function iso(?CarbonInterface $t): ?string
    {
        return $t ? $t->copy()->utc()->format('Y-m-d\TH:i:s\Z') : null;
    }

    // Accepts ints or digit-only strings (<=10 digits); anything else is returned untouched.
    public static function toInt(mixed $v): mixed
    {
        return (is_string($v) && preg_match('/\A\d{1,10}\z/', $v)) ? (int) $v : $v;
    }

    public static function intBetween(mixed $v, int $min, int $max): bool
    {
        return is_int($v) && $v >= $min && $v <= $max;
    }

    public static function likeEscape(string $s): string
    {
        return str_replace(['\\', '%', '_'], ['\\\\', '\\%', '\\_'], $s);
    }

    // [per_page, page] from query params
    public static function page(array $p, int $default = 20): array
    {
        $pp = (string) ($p['per_page'] ?? '');
        $per = preg_match('/\A\d+\z/', $pp) ? max(1, min(100, (int) $pp)) : $default;
        $pg = (string) ($p['page'] ?? '');
        $page = preg_match('/\A\d+\z/', $pg) ? max(1, (int) $pg) : 1;

        return [$per, $page];
    }

    // Client IP for rate limiting (rightmost X-Forwarded-For entry only when TRUST_PROXY=true).
    public static function clientIp(\Illuminate\Http\Request $r): string
    {
        if (config('redfish.trust_proxy')) {
            $parts = explode(',', (string) $r->header('X-Forwarded-For'));
            $fwd = trim((string) end($parts));
            if ($fwd !== '') {
                return $fwd;
            }
        }

        return (string) $r->server('REMOTE_ADDR');
    }

    public static function str(array $p, string $k): ?string
    {
        $v = $p[$k] ?? null;
        if (! is_string($v)) {
            return null;
        }
        $v = trim($v);

        return $v === '' ? null : $v;
    }

    public const MAX_NAME = 150;
    public static function sanitizeName(string $raw): ?string
    {
        $name = mb_convert_encoding($raw, 'UTF-8', 'UTF-8');           // scrub invalid bytes
        $parts = preg_split('#[/\\\\]#', $name);
        $name = (string) end($parts);                                  // drop any path part
        $name = preg_replace('/[^A-Za-z0-9 ._()\-]/u', '_', $name);   // whitelist characters
        $name = ltrim(trim(preg_replace('/\s+/', ' ', $name)), '.');   // no leading dots
        if ($name === '') {
            return null;
        }
        if (strlen($name) > self::MAX_NAME) {
            $ext = pathinfo($name, PATHINFO_EXTENSION);
            $ext = $ext === '' || strlen($ext) + 1 > 20 ? '' : '.'.$ext;
            $name = substr($name, 0, self::MAX_NAME - strlen($ext)).$ext;
        }

        return $name;
    }
}
