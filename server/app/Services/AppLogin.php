<?php

namespace App\Services;

use App\Models\User;
use App\Support\ApiError;
use App\Support\Util;
use Carbon\Carbon;
use Illuminate\Support\Facades\DB;

// App login: credentials -> role -> ban -> expiry -> device. Every failure throws
// immediately; nothing is written unless ALL checks pass (one transaction, row lock).
class AppLogin
{
    private const DEVICE_RE = '/\A[A-Za-z0-9._:\-]{1,128}\z/';

    public function attempt(array $d): array
    {
        // 0. Input
        $device = $d['device_id'] ?? null;
        if (! is_string($device) || trim($device) === '') {
            throw ApiError::badRequest('Device ID is required');
        }
        $device = trim($device);
        if (! preg_match(self::DEVICE_RE, $device)) {
            throw ApiError::badRequest('Invalid device ID');
        }

        // Server maintenance / offline stops login too (same codes as init: server_maintenance / server_offline).
        $server = (new ServerControl())->show();
        $status = $server['server_status'];
        if ($status !== 'online') {
            $msg = trim($server['server_message']) !== '' ? trim($server['server_message'])
                : ($status === 'maintenance' ? 'Server is under maintenance' : 'Server is offline');
            throw new ApiError(503, "server_{$status}", $msg);
        }

        $key = $d['key'] ?? null;
        $username = $d['username'] ?? null;
        $password = $d['password'] ?? null;

        // 1. Credentials (key, or username + password). One generic message for every failure.
        if (is_string($key) && trim($key) !== '' && $username === null && $password === null) {
            $user = strlen(trim($key)) <= 64 ? User::authenticateKey(trim($key)) : null;
        } elseif (is_string($username) && is_string($password) && trim($username) !== '' && $password !== '') {
            $user = strlen(trim($username)) <= 64 && strlen($password) <= 128
                ? User::authenticatePassword(trim($username), $password) : null;
        } else {
            throw ApiError::badRequest('Key, or username and password, is required');
        }
        if (! $user) {
            throw new ApiError(401, 'invalid_credentials', 'Invalid credentials');
        }

        $u = DB::transaction(function () use ($user, $device) {
            $u = User::where('id', $user->id)->lockForUpdate()->first();
            if (! $u) {
                throw new ApiError(401, 'invalid_credentials', 'Invalid credentials');
            }

            // 2. Role
            if ($u->role !== 'member') {
                throw new ApiError(403, 'role_not_allowed', 'This account type cannot use the app');
            }
            // 3. Banned
            if (! $u->isActive()) {
                throw new ApiError(403, 'banned', 'Your account is banned');
            }
            // 4. Expiry: NULL = fresh account, start the clock from "days".
            $changes = [];
            if ($u->expires_at === null) {
                if ($u->days === null || $u->days < 1) {
                    throw new ApiError(403, 'not_activated', 'Your account has no days assigned');
                }
                $changes['expires_at'] = Carbon::now('UTC')->addDays($u->days);
            } elseif ($u->isExpired()) {
                throw new ApiError(403, 'expired', 'Your subscription has expired');
            }
            // 5. Device
            $ids = $u->deviceIds();
            if (! in_array($device, $ids, true)) {
                if (count($ids) >= max(1, (int) $u->max_devices)) {
                    throw new ApiError(403, 'device_limit', 'Device limit reached');
                }
                $ids[] = $device;
                $changes['devices'] = implode(',', $ids);
            }
            if ($changes) {
                $u->update($changes);
            }

            return $u;
        });

        return $this->success($u);
    }

    private function success(User $u): array
    {
        return [
            'ok' => true,
            'user' => [
                'username' => $u->username,
                'seller' => $u->seller_id ? User::where('id', $u->seller_id)->value('username') : null,
                'registered_at' => Util::iso($u->registered_at),
                'expires_at' => Util::iso($u->expires_at),
                'days' => $u->days,
                'days_remaining' => $u->daysRemaining(),
                'devices' => count($u->deviceIds()).' from '.$u->max_devices,
            ],
        ];
    }
}
