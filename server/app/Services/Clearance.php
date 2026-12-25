<?php

namespace App\Services;

use App\Models\User;
use App\Support\ApiError;
use Carbon\Carbon;

// Security step the app calls when the socket connects and then every 10 minutes while it stays connected.
// The app sends { device_time, device_id, username }. The request is checked (the account must exist, be a member,
// active, not expired, and own that device) and EVERY request, allowed or not, is appended as one JSON line to
// <log dir>/YYYY-MM-DD.log (date = server date, UTC). A rejected request makes the app refuse the connection.
class Clearance
{
    private const DEVICE_RE = '/\A[A-Za-z0-9._:\-]{1,128}\z/';

    public function check(array $d, string $ip): array
    {
        $device = is_string($d['device_id'] ?? null) ? trim($d['device_id']) : '';
        $username = is_string($d['username'] ?? null) ? trim($d['username']) : '';
        $rawTime = is_string($d['device_time'] ?? null) ? trim($d['device_time']) : '';

        $result = 'ok';
        $skew = null;
        try {
            if ($device === '' || ! preg_match(self::DEVICE_RE, $device)) {
                throw ApiError::badRequest('Invalid device ID');
            }
            if ($username === '' || mb_strlen($username) > 64) {
                throw ApiError::badRequest('Invalid username');
            }
            if ($rawTime === '' || strlen($rawTime) > 40) {
                throw ApiError::badRequest('Invalid device time');
            }
            try {
                $deviceTime = Carbon::parse($rawTime);
            } catch (\Throwable) {
                throw ApiError::badRequest('Invalid device time');
            }
            $skew = Carbon::now('UTC')->timestamp - $deviceTime->timestamp;

            $u = User::where('username', $username)->first();
            if (! $u || $u->role !== 'member') {
                throw new ApiError(403, 'not_allowed', 'Not allowed');
            }
            if (! $u->isActive()) {
                throw new ApiError(403, 'banned', 'Your account is banned');
            }
            if ($u->isExpired()) {
                throw new ApiError(403, 'expired', 'Your subscription has expired');
            }
            if (! in_array($device, $u->deviceIds(), true)) {
                throw new ApiError(403, 'device_not_allowed', 'This device is not allowed');
            }
        } catch (ApiError $e) {
            $result = $e->errorCode;
            $this->log($ip, $device, $username, $rawTime, $skew, $result);
            throw $e;
        }

        $this->log($ip, $device, $username, $rawTime, $skew, $result);

        return ['ok' => true, 'server_time' => Carbon::now('UTC')->toIso8601String()];
    }

    private function log(string $ip, string $device, string $username, string $deviceTime, ?int $skew, string $result): void
    {
        $dir = rtrim((string) config('redfish.clearance_log_dir'), '/\\');
        if (! is_dir($dir) && ! @mkdir($dir, 0750, true) && ! is_dir($dir)) {
            return; // never block the app because the log cannot be written
        }
        $now = Carbon::now('UTC');
        $line = json_encode([
            'at' => $now->toIso8601String(), 'ip' => $ip, 'username' => mb_substr($username, 0, 64),
            'device_id' => mb_substr($device, 0, 128), 'device_time' => mb_substr($deviceTime, 0, 40),
            'skew_s' => $skew, 'result' => $result,
        ], JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE | JSON_INVALID_UTF8_SUBSTITUTE);
        @file_put_contents($dir.DIRECTORY_SEPARATOR.$now->format('Y-m-d').'.log', $line."\n", FILE_APPEND | LOCK_EX);
    }
}
