<?php

namespace App\Http\Middleware;

use App\Models\User;
use App\Support\ApiError;
use Closure;
use Illuminate\Http\Request;

// role            -> any logged-in user
// role:owner,admin -> only those roles
class RequireRole
{
    public function handle(Request $request, Closure $next, string ...$roles)
    {
        $user = self::currentUser($request);
        if (! $user) {
            throw ApiError::unauthorized();
        }
        if ($roles && ! in_array($user->role, $roles, true)) {
            throw ApiError::forbidden();
        }

        return $next($request);
    }

    public static function currentUser(Request $request): ?User
    {
        if ($request->attributes->has('user')) {
            return $request->attributes->get('user');
        }

        $session = $request->session();
        $uid = $session->get('uid');
        $user = $uid ? User::find($uid) : null;
        // Inactive users and sessions that predate a password change are dropped.
        if (! $user || ! $user->isActive() || $session->get('pv') !== $user->sessionFingerprint()) {
            $session->flush();
            $user = null;
        }
        $request->attributes->set('user', $user);

        return $user;
    }
}
