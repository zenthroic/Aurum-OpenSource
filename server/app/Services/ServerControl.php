<?php

namespace App\Services;

use App\Support\ApiError;
use Illuminate\Support\Facades\DB;

// One server, one app. Everyone logged in can read; owner/admin can edit.
class ServerControl
{
    private const STATUSES = ['online', 'maintenance', 'offline'];
    private const DEFAULT_SERVER_NAME = 'Aurum Server';
    private const MAX_NAME = 64;
    private const MAX_MESSAGE = 200;

    public function show(): array
    {
        return [
            'server_name' => Settings::get('server_name', self::DEFAULT_SERVER_NAME),
            'server_status' => Settings::get('server_status', 'online'),
            'server_message' => Settings::get('server_message', ''),
            'app_name' => Settings::get('app_name', AppManagement::DEFAULT_APP_NAME),
            'app_status' => Settings::get('app_status', 'online'),
            'app_message' => Settings::get('app_message', ''),
        ];
    }

    // Partial update: only the provided keys change. All input is validated before saving.
    public function update(array $p): array
    {
        $errors = [];
        $changes = [];

        foreach (['server_name', 'app_name'] as $key) {
            if (! array_key_exists($key, $p)) {
                continue;
            }
            $v = $p[$key];
            if (is_string($v)) {
                $v = trim($v);
            }
            if (! is_string($v) || $v === '') {
                $errors[$key] = 'is required';
            } elseif (mb_strlen($v) > self::MAX_NAME) {
                $errors[$key] = 'must be at most '.self::MAX_NAME.' characters';
            } else {
                $changes[$key] = $v;
            }
        }

        foreach (['server_status', 'app_status'] as $key) {
            if (! array_key_exists($key, $p)) {
                continue;
            }
            if (is_string($p[$key]) && in_array($p[$key], self::STATUSES, true)) {
                $changes[$key] = $p[$key];
            } else {
                $errors[$key] = 'must be one of: '.implode(', ', self::STATUSES);
            }
        }

        // Message rule (server and app alike): online = no message (cleared); maintenance/offline = short description required.
        foreach (['server', 'app'] as $who) {
            $sk = $who.'_status';
            $mk = $who.'_message';
            $status = $changes[$sk] ?? Settings::get($sk, 'online');
            if (! array_key_exists($sk, $changes) && ! array_key_exists($mk, $p)) {
                continue;
            }
            if ($status === 'online') {
                $changes[$mk] = '';

                continue;
            }
            $m = array_key_exists($mk, $p) ? $p[$mk] : Settings::get($mk, '');
            if (is_string($m)) {
                $m = trim($m);
            }
            if (! is_string($m) || $m === '') {
                $errors[$mk] = 'is required when the '.$who.' is not online';
            } elseif (mb_strlen($m) > self::MAX_MESSAGE) {
                $errors[$mk] = 'must be at most '.self::MAX_MESSAGE.' characters';
            } else {
                $changes[$mk] = $m;
            }
        }

        if ($errors) {
            throw ApiError::validation('Please fix the highlighted fields', $errors);
        }
        if (! $changes) {
            throw ApiError::validation('Nothing to update', []);
        }

        DB::transaction(function () use ($changes) {
            foreach ($changes as $k => $v) {
                Settings::set($k, $v);
            }
        });

        return $this->show();
    }
}
