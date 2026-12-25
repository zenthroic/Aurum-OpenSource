<?php

namespace App\Services;

use Illuminate\Support\Facades\DB;

// Tiny key/value helper over the `settings` table.
class Settings
{
    public static function get(string $key, ?string $default = null): ?string
    {
        $row = DB::table('settings')->where('key', $key)->value('value');

        return $row === null ? $default : $row;
    }

    public static function set(string $key, mixed $value): void
    {
        $now = now('UTC');
        DB::table('settings')->upsert(
            [['key' => $key, 'value' => (string) $value, 'updated_at' => $now]],
            ['key'],
            ['value', 'updated_at']
        );
    }
}
