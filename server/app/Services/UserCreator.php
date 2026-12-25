<?php

namespace App\Services;

use App\Models\User;
use App\Support\ApiError;
use App\Support\Util;
use Illuminate\Database\UniqueConstraintViolationException;
use Illuminate\Support\Facades\DB;

// Creates a user on behalf of an owner / admin / reseller.
// Validation lives here (backend is the source of truth).
class UserCreator
{
    private const USERNAME_RE = '/\A[A-Za-z0-9_.-]{3,32}\z/';
    private const KEY_RE = '/\A[A-Za-z0-9_-]{8,64}\z/';

    // A user can only create roles below their own.
    private const CREATABLE = [
        'owner' => ['admin', 'reseller', 'member'],
        'admin' => ['reseller', 'member'],
        'reseller' => ['member'],
    ];

    private array $errors = [];

    public function __construct(private User $creator, private array $p) {}

    public function call(): array
    {
        return $this->create($this->validate());
    }

    private function validate(): array
    {
        $allowed = self::CREATABLE[$this->creator->role] ?? [];

        $username = Util::str($this->p, 'username');
        $password = $this->p['password'] ?? null;
        $key = Util::str($this->p, 'key');
        $role = Util::str($this->p, 'role');

        if ($username === null) {
            $this->errors['username'] = 'is required';
        } elseif (! preg_match(self::USERNAME_RE, $username)) {
            $this->errors['username'] = 'must be 3-32 characters: letters, numbers, . _ -';
        }

        if (! is_string($password) || $password === '') {
            $this->errors['password'] = 'is required';
        } elseif (mb_strlen($password) < 8 || mb_strlen($password) > 128) {
            $this->errors['password'] = 'must be 8-128 characters';
        }

        if ($key === null) {
            $this->errors['key'] = 'is required';
        } elseif (! preg_match(self::KEY_RE, $key)) {
            $this->errors['key'] = 'must be 8-64 characters: letters, numbers, - _';
        }

        if ($role === null) {
            $this->errors['role'] = 'is required';
        } elseif (! in_array($role, User::ROLES, true)) {
            $this->errors['role'] = 'is not a valid role';
        } elseif (! in_array($role, $allowed, true)) {
            throw ApiError::forbidden("You cannot create a user with the {$role} role");
        }

        $days = $this->int('days', 1, 3650);
        $maxReset = $this->int('max_reset', 0, 1000);
        $maxDevices = $this->int('max_devices', 1, 1000);
        $balance = $role === 'reseller' ? $this->int('balance', 0, 1_000_000_000, 0) : 0;

        if ($username !== null && ! isset($this->errors['username'])
            && User::whereRaw('LOWER(username) = ?', [strtolower($username)])->exists()) {
            $this->errors['username'] = 'is already taken';
        }
        if ($key !== null && ! isset($this->errors['key']) && User::where('key', $key)->exists()) {
            $this->errors['key'] = 'is already in use';
        }

        if ($this->errors) {
            throw ApiError::validation('Please fix the highlighted fields', $this->errors);
        }

        return compact('username', 'password', 'key', 'role', 'days', 'maxReset', 'maxDevices', 'balance');
    }

    private function create(array $a): array
    {
        $now = now('UTC');
        $cost = 0;
        $sellerBalance = null;

        try {
            $user = DB::transaction(function () use ($a, $now, &$cost, &$sellerBalance) {
                $seller = User::where('id', $this->creator->id)->lockForUpdate()->first();
                if (! $seller || ! $seller->isActive()) {
                    throw ApiError::unauthorized();
                }

                // Only resellers pay: days x devices (1 credit per day per device).
                if ($seller->role === 'reseller') {
                    $cost = $a['days'] * $a['maxDevices'];
                    if ($seller->balance < $cost) {
                        throw new ApiError(422, 'insufficient_balance',
                            "Insufficient balance: this costs {$cost} credits but you have {$seller->balance}.",
                            ['cost' => $cost, 'balance' => $seller->balance]);
                    }
                    $seller->update(['balance' => $seller->balance - $cost]);
                    $sellerBalance = $seller->balance;
                }

                return User::create([
                    'username' => $a['username'],
                    'password_hash' => User::hashPassword($a['password']),
                    'key' => $a['key'],
                    'role' => $a['role'],
                    'status' => 'active',
                    'registered_at' => $now,
                    // Expiry is NOT set here: the user keeps the granted days until it is started.
                    'expires_at' => null,
                    'days' => $a['days'],
                    'seller_id' => $seller->id,
                    'balance' => $a['balance'],
                    'max_reset' => $a['maxReset'],
                    'reset_used' => 0,
                    'max_devices' => $a['maxDevices'],
                ]);
            });
        } catch (UniqueConstraintViolationException) {
            // Race between the pre-check and the insert; the transaction rolled back.
            throw ApiError::validation('Username or key is already in use', ['username' => 'or key may already be in use']);
        }

        return ['user' => $user->publicHash(), 'cost' => $cost, 'seller_balance' => $sellerBalance];
    }

    private function int(string $field, int $min, int $max, ?int $default = null): ?int
    {
        $v = $this->p[$field] ?? null;
        if ($v === null || $v === '') {
            if ($default !== null) {
                return $default;
            }
            $this->errors[$field] = 'is required';

            return null;
        }
        $v = Util::toInt($v);
        if (! Util::intBetween($v, $min, $max)) {
            $this->errors[$field] = "must be a whole number between {$min} and {$max}";

            return null;
        }

        return $v;
    }
}
