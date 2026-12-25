<?php

namespace Database\Seeders;

use App\Models\User;
use Illuminate\Database\Seeder;

class DatabaseSeeder extends Seeder
{
    public function run(): void
    {
        $username = trim((string) config('redfish.owner_username'));
        $password = (string) config('redfish.owner_password');

        if ($username === '' || $password === '') {
            $this->command->error('OWNER_USERNAME and OWNER_PASSWORD must be set in .env');

            return;
        }
        if (strlen($password) < 8) {
            $this->command->error('OWNER_PASSWORD must be at least 8 characters');

            return;
        }
        if (User::where('role', 'owner')->exists()) {
            $this->command->info('Owner already exists, nothing to do.');

            return;
        }

        User::create([
            'username' => $username,
            'password_hash' => User::hashPassword($password),
            'role' => 'owner',
            'status' => 'active',
            'registered_at' => now('UTC'),
            'expires_at' => null,
            'balance' => 0,
            'max_reset' => 0,
            'reset_used' => 0,
            'max_devices' => 0,
        ]);
        $this->command->info("Owner '{$username}' created.");
    }
}
