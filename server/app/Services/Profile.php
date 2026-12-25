<?php

namespace App\Services;

use App\Models\User;
use App\Support\ApiError;
use App\Support\RateLimiter;
use Illuminate\Support\Facades\DB;

// Self-service actions for the logged-in user.
class Profile
{
    public function __construct(private User $user) {}

    public function show(): array
    {
        return ['user' => $this->payload($this->user)];
    }

    public function changePassword(array $params): array
    {
        $current = $params['current_password'] ?? null;
        $new = $params['new_password'] ?? null;
        $errors = [];

        if (! is_string($current) || $current === '') {
            $errors['current_password'] = 'is required';
        }
        if (! is_string($new) || $new === '') {
            $errors['new_password'] = 'is required';
        } elseif (mb_strlen($new) < 8 || mb_strlen($new) > 128) {
            $errors['new_password'] = 'must be 8-128 characters';
        } elseif ($new === $current) {
            $errors['new_password'] = 'must be different from the current password';
        }
        if ($errors) {
            throw ApiError::validation('Please fix the highlighted fields', $errors);
        }

        $limiter = new RateLimiter('password', 5, 15 * 60);
        $key = 'user:'.$this->user->id;
        if ($limiter->blocked($key)) {
            throw ApiError::tooMany();
        }
        if (! $this->user->passwordOk($current)) {
            $limiter->recordFailure($key);
            throw ApiError::validation('Current password is incorrect', ['current_password' => 'is incorrect']);
        }

        $limiter->clear($key);
        $this->user->update(['password_hash' => User::hashPassword($new)]);

        return ['ok' => true];
    }

    public function setAvatar(mixed $upload): array
    {
        (new Avatar)->set($this->user, $upload);

        return ['user' => $this->payload($this->user->refresh())];
    }

    public function removeAvatar(): array
    {
        (new Avatar)->remove($this->user);

        return ['user' => $this->payload($this->user->refresh())];
    }

    // Clears device bindings and uses one reset. Blocked at max_reset.
    public function resetDevice(): array
    {
        $user = DB::transaction(function () {
            $user = User::where('id', $this->user->id)->lockForUpdate()->first();
            if ($user->reset_used >= $user->max_reset) {
                throw new ApiError(422, 'reset_limit_reached', 'You have used all your device resets',
                    ['reset_used' => $user->reset_used, 'max_reset' => $user->max_reset]);
            }
            DB::table('devices')->where('user_id', $user->id)->delete();
            $user->update(['reset_used' => $user->reset_used + 1, 'devices' => null]);

            return $user;
        });

        return ['user' => $this->payload($user)];
    }

    private function payload(User $user): array
    {
        return $user->publicHash() + ['devices_used' => count($user->deviceIds())];
    }
}
