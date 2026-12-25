<?php

namespace App\Services;

use App\Models\User;
use App\Support\ApiError;
use App\Support\Util;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Support\Facades\DB;

// List and act on users. Every action is permission-checked here: the target must be
// inside the actor's visibility (Global Rules) and the actor can never act on themselves.
class UserManager
{
    private const MAX_BALANCE = 2_000_000_000;

    public function __construct(private User $actor) {}

    public function list(array $params): array
    {
        $q = $this->scope();

        $role = (string) ($params['role'] ?? '');
        if (in_array($role, User::ROLES, true)) {
            $q->where('role', $role);
        }

        $now = now('UTC');
        switch ((string) ($params['status'] ?? '')) {
            case 'active':
                $q->where('status', 'active')->where(fn ($w) => $w->whereNull('expires_at')->orWhere('expires_at', '>=', $now));
                break;
            case 'banned':
                $q->where('status', 'banned');
                break;
            case 'expired':
                $q->where('status', 'active')->where('expires_at', '<', $now);
                break;
        }

        $term = mb_substr(trim((string) ($params['search'] ?? '')), 0, 64);
        if ($term !== '') {
            $q->where('username', 'like', '%'.Util::likeEscape($term).'%');
        }

        [$perPage, $page] = Util::page($params);
        $total = (clone $q)->count();
        $totalPages = max((int) ceil($total / $perPage), 1);
        $page = min($page, $totalPages);

        $rows = $q->orderByDesc('created_at')->orderByDesc('id')->offset(($page - 1) * $perPage)->limit($perPage)->get();

        return ['users' => $this->rowsFor($rows->all()), 'page' => $page, 'per_page' => $perPage, 'total' => $total, 'total_pages' => $totalPages];
    }

    public function ban(int $id): array { return $this->changeStatus($id, 'banned'); }

    public function unban(int $id): array { return $this->changeStatus($id, 'active'); }

    // No refund. Users created by the deleted user stay (seller_id is set NULL).
    public function destroy(int $id): array
    {
        $target = $this->find($id);
        $avatar = $target->avatar;
        $target->delete();
        (new Avatar)->purge($avatar);

        return ['ok' => true];
    }

    // Renew / add days. Resellers pay days x target's device count.
    public function renew(int $id, array $params): array
    {
        $days = $this->int($params['days'] ?? null, 'days', 1, 3650);
        $cost = 0;
        $sellerBalance = null;

        $target = DB::transaction(function () use ($id, $days, &$cost, &$sellerBalance) {
            $target = $this->find($id, true);

            if ($this->actor->role === 'reseller') {
                $seller = User::where('id', $this->actor->id)->lockForUpdate()->first();
                $cost = $days * $target->max_devices;
                if ($seller->balance < $cost) {
                    throw new ApiError(422, 'insufficient_balance',
                        "Insufficient balance: this costs {$cost} credits but you have {$seller->balance}.",
                        ['cost' => $cost, 'balance' => $seller->balance]);
                }
                $seller->update(['balance' => $seller->balance - $cost]);
                $sellerBalance = $seller->balance;
            }

            if ($target->expires_at === null && $target->days !== null) {
                // Pending user (expiry not started): add to the granted days, do not start the clock.
                $target->update(['days' => $target->days + $days]);
            } else {
                $now = now('UTC');
                $base = $target->expires_at && $target->expires_at->gt($now) ? $target->expires_at->copy() : $now;
                $target->update(['expires_at' => $base->addDays($days)]);
            }

            return $target;
        });

        return ['user' => $this->rowsFor([$target])[0], 'cost' => $cost, 'seller_balance' => $sellerBalance];
    }

    // Clears device bindings. Free for sellers; does not touch reset_used.
    public function resetDevices(int $id): array
    {
        $target = $this->find($id);
        DB::table('devices')->where('user_id', $target->id)->delete();
        $target->update(['devices' => null]);

        return ['user' => $this->rowsFor([$target])[0]];
    }

    // Owner and admin only, resellers only.
    public function addBalance(int $id, array $params): array
    {
        if (! in_array($this->actor->role, ['owner', 'admin'], true)) {
            throw ApiError::forbidden();
        }
        $amount = $this->int($params['amount'] ?? null, 'amount', 1, 1_000_000_000);

        $target = DB::transaction(function () use ($id, $amount) {
            $target = $this->find($id, true);
            if ($target->role !== 'reseller') {
                throw ApiError::validation('Balance can only be added to resellers', ['amount' => 'target is not a reseller']);
            }
            $new = $target->balance + $amount;
            if ($new > self::MAX_BALANCE) {
                throw ApiError::validation('Balance too large', ['amount' => 'would exceed '.self::MAX_BALANCE]);
            }
            $target->update(['balance' => $new]);

            return $target;
        });

        return ['user' => $this->rowsFor([$target])[0]];
    }

    private function scope(): Builder
    {
        return User::visibleTo($this->actor)->where('id', '!=', $this->actor->id);
    }

    private function find(int $id, bool $lock = false): User
    {
        if ($id < 1 || $id > 2147483647) {
            throw ApiError::notFound('User not found');
        }
        $q = $this->scope()->where('id', $id);
        if ($lock) {
            $q->lockForUpdate();
        }

        return $q->first() ?? throw ApiError::notFound('User not found');
    }

    private function changeStatus(int $id, string $status): array
    {
        $target = $this->find($id);
        $target->update(['status' => $status]);

        return ['user' => $this->rowsFor([$target])[0]];
    }

    private function int(mixed $v, string $field, int $min, int $max): int
    {
        $v = Util::toInt($v);
        if (! Util::intBetween($v, $min, $max)) {
            throw ApiError::validation("Invalid {$field}", [$field => "must be a whole number between {$min} and {$max}"]);
        }

        return $v;
    }

    private function rowsFor(array $users): array
    {
        $ids = array_map(fn ($u) => $u->id, $users);
        $sellerIds = array_values(array_unique(array_filter(array_map(fn ($u) => $u->seller_id, $users))));
        $sellerNames = $sellerIds ? User::whereIn('id', $sellerIds)->pluck('username', 'id')->all() : [];
        $canBalance = in_array($this->actor->role, ['owner', 'admin'], true);

        return array_map(fn (User $u) => [
            'id' => $u->id,
            'username' => $u->username,
            'role' => $u->role,
            'status' => $u->status,
            'expired' => $u->isActive() && $u->isExpired(),
            'seller' => $sellerNames[$u->seller_id] ?? null,
            'expires_at' => Util::iso($u->expires_at),
            'days' => $u->days,
            'days_remaining' => $u->daysRemaining(),
            'devices_used' => count($u->deviceIds()),
            'max_devices' => $u->max_devices,
            'reset_used' => $u->reset_used,
            'max_reset' => $u->max_reset,
            'balance' => $u->role === 'reseller' ? $u->balance : null,
            'can_add_balance' => $canBalance && $u->role === 'reseller',
        ], $users);
    }
}
