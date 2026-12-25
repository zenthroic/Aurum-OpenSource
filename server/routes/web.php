<?php

use App\Http\Controllers\ApiController as A;
use App\Http\Controllers\AppController;
use App\Support\ApiError;
use Illuminate\Support\Facades\Route;

Route::prefix('api')->middleware('apiguard')->group(function () {
    Route::post('login', [A::class, 'login']);
    Route::post('logout', [A::class, 'logout']);

    // any logged-in role
    Route::middleware('role')->group(function () {
        Route::get('me', [A::class, 'me']);
        Route::get('dashboard', [A::class, 'dashboard']);
        Route::get('profile', [A::class, 'profileShow']);
        Route::post('profile/password', [A::class, 'profilePassword']);
        Route::post('profile/reset-device', [A::class, 'profileResetDevice']);
        Route::get('profile/avatar', [A::class, 'profileAvatarGet']);
        Route::post('profile/avatar', [A::class, 'profileAvatarSet']);
        Route::delete('profile/avatar', [A::class, 'profileAvatarRemove']);
        Route::get('server-control', [A::class, 'serverShow']);
    });

    Route::post('server-control', [A::class, 'serverUpdate'])->middleware('role:owner,admin');

    // owner only
    Route::middleware('role:owner')->group(function () {
        Route::get('app-management', [A::class, 'appShow']);
        Route::post('app-management/name', [A::class, 'appName']);

        Route::get('update-management', [A::class, 'updatesShow']);
        Route::post('update-management', [A::class, 'updatesSave']);

    });

    // owner, admin, reseller (permissions + visibility enforced in UserManager)
    Route::middleware('role:owner,admin,reseller')->group(function () {
        Route::post('users', [A::class, 'usersCreate']);
        Route::get('users', [A::class, 'usersList']);
        Route::post('users/{id}/{action}', [A::class, 'userAction'])->where('id', '[0-9]{1,10}')
            ->where('action', 'ban|unban|renew|reset-device|add-balance');
        Route::delete('users/{id}', [A::class, 'userDestroy'])->where('id', '[0-9]{1,10}');
    });

    Route::any('{any?}', fn () => throw ApiError::notFound('Route not found'))->where('any', '.*');
});

// App endpoints (stateless: no session, no cookies).
Route::prefix('endpoint')->withoutMiddleware([
    \Illuminate\Cookie\Middleware\EncryptCookies::class,
    \Illuminate\Cookie\Middleware\AddQueuedCookiesToResponse::class,
    \Illuminate\Session\Middleware\StartSession::class,
    \Illuminate\Foundation\Http\Middleware\VerifyCsrfToken::class,
    \Illuminate\View\Middleware\ShareErrorsFromSession::class,
])->group(function () {
    Route::post('init', [AppController::class, 'init'])->middleware('apiguard');
    Route::post('login', [AppController::class, 'login'])->middleware('apiguard');
    Route::post('clearance', [AppController::class, 'clearance'])->middleware('apiguard');
});

// Public APK download for apps (the file set in Update management). Not behind login.
Route::get('update/download', [A::class, 'updateDownload']);

// SPA: anything that is not /api and not a real file in public/ gets index.html (Vue Router history mode).
Route::fallback(function () {
    $index = public_path('index.html');
    abort_unless(is_file($index), 404);

    return response()->file($index, ['Content-Type' => 'text/html; charset=UTF-8']);
});
