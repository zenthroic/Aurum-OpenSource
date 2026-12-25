<?php

namespace App\Http\Controllers;

use App\Http\Middleware\RequireRole;
use App\Models\User;
use App\Services\AppManagement;
use App\Services\Avatar;
use App\Services\Dashboard;
use App\Services\Profile;
use App\Services\ServerControl;
use App\Services\UpdateManagement;
use App\Services\UserCreator;
use App\Services\UserManager;
use App\Support\ApiError;
use App\Support\RateLimiter;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\BinaryFileResponse;

class ApiController extends Controller
{
    private function user(Request $r): User
    {
        return RequireRole::currentUser($r);
    }

    private function body(Request $r): array
    {
        return $r->attributes->get('body', []);
    }

    // Client IP for rate limiting. Behind a reverse proxy set TRUST_PROXY=true so the
    // proxy-appended (rightmost) X-Forwarded-For entry is used.
    private function clientIp(Request $r): string
    {
        if (config('redfish.trust_proxy')) {
            $parts = explode(',', (string) $r->header('X-Forwarded-For'));
            $fwd = trim((string) end($parts));
            if ($fwd !== '') {
                return $fwd;
            }
        }

        return (string) $r->server('REMOTE_ADDR');
    }

    // ---- auth ---------------------------------------------------------------

    public function login(Request $r): JsonResponse
    {
        $limiter = new RateLimiter('login', 8, 15 * 60);
        $ip = $this->clientIp($r);
        if ($limiter->blocked($ip)) {
            throw ApiError::tooMany();
        }

        $d = $this->body($r);
        $key = $d['key'] ?? null;
        $username = $d['username'] ?? null;
        $password = $d['password'] ?? null;

        if (is_string($key) && trim($key) !== '' && $username === null && $password === null) {
            $user = strlen(trim($key)) <= 64 ? User::authenticateKey(trim($key)) : null;
        } elseif (is_string($username) && is_string($password) && trim($username) !== '' && $password !== '') {
            $user = strlen(trim($username)) <= 64 && strlen($password) <= 128
                ? User::authenticatePassword(trim($username), $password) : null;
        } else {
            throw ApiError::validation('Provide username and password, or a key', ['username' => 'required', 'password' => 'required']);
        }

        // Credentials must be correct AND status active. Same message for every failure.
        if (! $user || ! $user->isActive()) {
            $limiter->recordFailure($ip);
            throw new ApiError(401, 'invalid_credentials', 'Invalid credentials');
        }

        $limiter->clear($ip);
        $r->session()->flush();
        $r->session()->regenerate();
        $r->session()->put('uid', $user->id);
        $r->session()->put('pv', $user->sessionFingerprint());

        return response()->json(['user' => $user->publicHash()]);
    }

    public function logout(Request $r): JsonResponse
    {
        $r->session()->invalidate();

        return response()->json(['ok' => true]);
    }

    public function me(Request $r): JsonResponse
    {
        return response()->json(['user' => $this->user($r)->publicHash()]);
    }

    public function dashboard(Request $r): JsonResponse
    {
        return response()->json(Dashboard::for($this->user($r)));
    }

    // ---- profile ------------------------------------------------------------

    public function profileShow(Request $r): JsonResponse
    {
        return response()->json((new Profile($this->user($r)))->show());
    }

    public function profilePassword(Request $r): JsonResponse
    {
        $user = $this->user($r);
        $result = (new Profile($user))->changePassword($this->body($r));
        // Keep THIS session alive; every other session is invalidated.
        $r->session()->put('pv', $user->sessionFingerprint());

        return response()->json($result);
    }

    public function profileResetDevice(Request $r): JsonResponse
    {
        return response()->json((new Profile($this->user($r)))->resetDevice());
    }

    public function profileAvatarGet(Request $r)
    {
        [$path, $mime] = (new Avatar)->file($this->user($r));

        return response()->file($path, ['Content-Type' => $mime, 'X-Content-Type-Options' => 'nosniff']);
    }

    public function profileAvatarSet(Request $r): JsonResponse
    {
        $this->guardMultipart($r);

        return response()->json((new Profile($this->user($r)))->setAvatar($r->file('avatar')));
    }

    public function profileAvatarRemove(Request $r): JsonResponse
    {
        return response()->json((new Profile($this->user($r)))->removeAvatar());
    }

    // ---- app management (owner) --------------------------------------------

    public function appShow(): JsonResponse { return response()->json((new AppManagement)->show()); }

    public function appName(Request $r): JsonResponse { return response()->json((new AppManagement)->updateName($this->body($r))); }

    // ---- update management (owner) -----------------------------------------

    public function updatesShow(): JsonResponse { return response()->json((new UpdateManagement)->show()); }

    // JSON for a link, or multipart (version + apk) for a direct APK upload.
    public function updatesSave(Request $r): JsonResponse
    {
        $origin = $r->getSchemeAndHttpHost();
        if (str_starts_with(strtolower((string) $r->header('Content-Type')), 'multipart/form-data')) {
            if ($r->header('X-Requested-With') !== 'RedFish') {
                throw ApiError::badRequest('Missing X-Requested-With header');
            }
            if ((int) $r->server('CONTENT_LENGTH') > config('redfish.max_file_size') + 2 * 1024 * 1024) {
                throw ApiError::tooLarge('File is larger than 100 MB');
            }

            return response()->json((new UpdateManagement)->update($r->post(), $r->file('apk'), $origin));
        }

        return response()->json((new UpdateManagement)->update($this->body($r), null, $origin));
    }

    // Public (no login): the apps download the latest uploaded APK from here.
    public function updateDownload(): BinaryFileResponse
    {
        [$path, $name] = (new UpdateManagement)->apk();

        return response()->download($path, $name, [
            'Content-Type' => 'application/vnd.android.package-archive',
            'X-Content-Type-Options' => 'nosniff',
            'Cache-Control' => 'no-cache',
        ], 'attachment');
    }

    // ---- server control -----------------------------------------------------

    public function serverShow(Request $r): JsonResponse
    {
        $can = in_array($this->user($r)->role, ['owner', 'admin'], true);

        return response()->json((new ServerControl)->show() + ['can_edit' => $can]);
    }

    public function serverUpdate(Request $r): JsonResponse
    {
        return response()->json((new ServerControl)->update($this->body($r)) + ['can_edit' => true]);
    }

    // ---- files (owner) ------------------------------------------------------

    // ---- config files (owner) ----------------------------------------------

    // Multipart (key + version + file). Same cross-site protections as file uploads.
    private function guardMultipart(Request $r): void
    {
        if ($r->header('X-Requested-With') !== 'RedFish') {
            throw ApiError::badRequest('Missing X-Requested-With header');
        }
        if (! str_starts_with(strtolower((string) $r->header('Content-Type')), 'multipart/form-data')) {
            throw ApiError::badRequest('Content-Type must be multipart/form-data');
        }
        if ((int) $r->server('CONTENT_LENGTH') > config('redfish.max_file_size') + 2 * 1024 * 1024) {
            throw ApiError::tooLarge('File is larger than 100 MB');
        }
    }

    // ---- users --------------------------------------------------------------

    public function usersCreate(Request $r): JsonResponse
    {
        return response()->json((new UserCreator($this->user($r), $this->body($r)))->call(), 201);
    }

    public function usersList(Request $r): JsonResponse
    {
        return response()->json((new UserManager($this->user($r)))->list($r->query()));
    }

    public function userAction(Request $r, int $id, string $action): JsonResponse
    {
        $m = new UserManager($this->user($r));

        return response()->json(match ($action) {
            'ban' => $m->ban($id),
            'unban' => $m->unban($id),
            'renew' => $m->renew($id, $this->body($r)),
            'reset-device' => $m->resetDevices($id),
            'add-balance' => $m->addBalance($id, $this->body($r)),
            default => throw ApiError::notFound('Route not found'),
        });
    }

    public function userDestroy(Request $r, int $id): JsonResponse
    {
        return response()->json((new UserManager($this->user($r)))->destroy($id));
    }
}
