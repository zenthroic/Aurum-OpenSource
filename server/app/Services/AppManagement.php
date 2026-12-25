<?php

namespace App\Services;

use App\Support\ApiError;

// Owner-only: app name.
class AppManagement
{
    public const DEFAULT_APP_NAME = 'Aurum';

    public function show(): array
    {
        return ['app_name' => Settings::get('app_name', self::DEFAULT_APP_NAME)];
    }

    public function updateName(array $p): array
    {
        $name = $p['app_name'] ?? null;
        if (is_string($name)) {
            $name = trim($name);
        }
        if (! is_string($name) || $name === '') {
            throw ApiError::validation('Invalid app name', ['app_name' => 'is required']);
        }
        if (mb_strlen($name) > 64) {
            throw ApiError::validation('Invalid app name', ['app_name' => 'must be at most 64 characters']);
        }
        Settings::set('app_name', $name);

        return ['app_name' => $name];
    }
}
