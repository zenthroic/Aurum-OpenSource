<?php

namespace App\Services;

use App\Models\User;
use App\Support\Util;
use Illuminate\Database\Eloquent\Builder;

class Dashboard
{
    public static function for(User $user): array
    {
        return match ($user->role) {
            'owner', 'admin' => self::adminCards($user),
            'reseller' => self::resellerCards($user),
            default => self::memberCards($user),
        };
    }

    // Buckets are mutually exclusive: banned, then expired, then active.
    private static function breakdown(Builder $q): array
    {
        $now = now('UTC');
        $total = (clone $q)->count();
        $banned = (clone $q)->where('status', 'banned')->count();
        $expired = (clone $q)->where('status', 'active')->where('expires_at', '<', $now)->count();

        return ['total' => $total, 'active' => $total - $banned - $expired, 'banned' => $banned, 'expired' => $expired];
    }

    private static function adminCards(User $user): array
    {
        // Same set as Manage Users: everyone visible except the viewer.
        $q = User::visibleTo($user)->where('id', '!=', $user->id);
        $s = self::breakdown($q);

        return [
            'role' => $user->role,
            'cards' => [
                'total_users' => $s['total'],
                'active' => $s['active'],
                'banned' => $s['banned'],
                'expired' => $s['expired'],
                'resellers' => (clone $q)->where('role', 'reseller')->count(),
            ],
        ];
    }

    private static function resellerCards(User $user): array
    {
        $s = self::breakdown(User::visibleTo($user));

        return [
            'role' => $user->role,
            'cards' => [
                'own_users' => $s['total'],
                'active' => $s['active'],
                'expired' => $s['expired'],
                'balance' => $user->balance,
            ],
        ];
    }

    private static function memberCards(User $user): array
    {
        return [
            'role' => $user->role,
            'cards' => [
                'expires_at' => Util::iso($user->expires_at),
                'days_remaining' => $user->daysRemaining(),
                'status' => $user->isExpired() && $user->isActive() ? 'expired' : $user->status,
            ],
        ];
    }
}
