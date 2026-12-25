<?php

namespace App\Models;

use App\Support\Util;
use Carbon\Carbon;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;

class User extends Model
{
    protected $table = 'users';
    protected $guarded = [];
    protected $hidden = ['password_hash'];
    protected $casts = [
        'registered_at' => 'datetime',
        'expires_at' => 'datetime',
        'days' => 'integer',
        'balance' => 'integer',
        'max_reset' => 'integer',
        'reset_used' => 'integer',
        'max_devices' => 'integer',
    ];

    public const ROLES = ['owner', 'admin', 'reseller', 'member'];
    public const BCRYPT_COST = 12;

    // Users a viewer may see (Global Rules: reseller visibility).
    public static function visibleTo(User $viewer): Builder
    {
        $q = static::query();

        return match ($viewer->role) {
            'owner' => $q,
            'admin' => $q->whereIn('role', ['reseller', 'member']),
            'reseller' => $q->where('role', 'member')->where('seller_id', $viewer->id),
            default => $q->whereRaw('1 = 0'),
        };
    }

    public static function hashPassword(string $plain): string
    {
        return password_hash($plain, PASSWORD_BCRYPT, ['cost' => self::BCRYPT_COST]);
    }

    public static function authenticatePassword(string $username, string $password): ?User
    {
        $user = static::where('username', $username)->first();
        if ($user) {
            return $user->passwordOk($password) ? $user : null;
        }
        // Dummy comparison so unknown usernames take similar time.
        password_verify($password, self::dummyHash());

        return null;
    }

    public static function authenticateKey(string $key): ?User
    {
        $u = static::where('key', $key)->first();

        // The DB collation ignores case; keys are exact-case, so confirm (timing-safe).
        return $u && is_string($u->key) && hash_equals($u->key, $key) ? $u : null;
    }

    private static function dummyHash(): string
    {
        static $h = null;

        return $h ??= self::hashPassword('redfish-dummy-password');
    }

    public function passwordOk(string $plain): bool
    {
        return password_verify($plain, $this->password_hash);
    }

    // Changes whenever the password changes, so old sessions stop working.
    public function sessionFingerprint(): string
    {
        return substr(hash('sha256', $this->id.':'.$this->password_hash), 0, 24);
    }

    // Device IDs bound to this user (users.devices, comma separated).
    public function deviceIds(): array
    {
        return array_values(array_filter(array_map('trim', explode(',', (string) $this->devices)), fn ($d) => $d !== ''));
    }

    public function isActive(): bool
    {
        return $this->status === 'active';
    }

    public function isExpired(): bool
    {
        return $this->expires_at !== null && $this->expires_at->lt(Carbon::now('UTC'));
    }

    public function daysRemaining(): ?int
    {
        if ($this->expires_at === null) {
            // Pending: days granted but the clock has not started yet.
            return $this->days;
        }
        $seconds = $this->expires_at->getTimestamp() - time();

        return $seconds <= 0 ? 0 : (int) ceil($seconds / 86400);
    }

    public function publicHash(): array
    {
        return [
            'id' => $this->id,
            'username' => $this->username,
            'role' => $this->role,
            'status' => $this->status,
            'registered_at' => Util::iso($this->registered_at),
            'expires_at' => Util::iso($this->expires_at),
            'days' => $this->days,
            'days_remaining' => $this->daysRemaining(),
            'balance' => $this->role === 'reseller' ? $this->balance : null,
            'max_devices' => $this->max_devices,
            'max_reset' => $this->max_reset,
            'reset_used' => $this->reset_used,
            'avatar' => $this->avatar ? substr($this->avatar, 0, 8) : null, // cache-busting version; null = no avatar
        ];
    }
}
