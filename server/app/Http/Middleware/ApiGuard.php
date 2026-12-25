<?php

namespace App\Http\Middleware;

use App\Support\ApiError;
use Closure;
use Illuminate\Http\Request;

// Security headers + CSRF-style guard: state-changing requests must be JSON
// (cannot be sent by a cross-site HTML form). Combined with SameSite=Lax cookies.
class ApiGuard
{
    private const UNSAFE = ['POST', 'PUT', 'PATCH', 'DELETE'];

    public function handle(Request $request, Closure $next)
    {
        $request->attributes->set('body', []);

        if (in_array($request->method(), self::UNSAFE, true) && ! $this->isUpload($request)) {
            if ((int) $request->server('CONTENT_LENGTH') > config('redfish.json_body_limit')) {
                throw ApiError::tooLarge('Request body is too large');
            }
            if (! str_starts_with(strtolower((string) $request->header('Content-Type')), 'application/json')) {
                throw ApiError::badRequest('Content-Type must be application/json');
            }
            $raw = $request->getContent();
            if (strlen($raw) > config('redfish.json_body_limit')) {
                throw ApiError::tooLarge('Request body is too large');
            }
            if (trim($raw) !== '') {
                $data = json_decode($raw, true);
                if (json_last_error() !== JSON_ERROR_NONE) {
                    throw ApiError::badRequest('Invalid JSON body');
                }
                $request->attributes->set('body', is_array($data) ? $data : []);
            }
        }

        $response = $next($request);

        $response->headers->add([
            'X-Content-Type-Options' => 'nosniff',
            'Cache-Control' => 'no-store',
            'X-Frame-Options' => 'DENY',
            'Referrer-Policy' => 'no-referrer',
            'Permissions-Policy' => 'camera=(), microphone=(), geolocation=()',
            'Content-Security-Policy' => "default-src 'none'; frame-ancestors 'none'",
        ]);

        return $response;
    }

    private function isUpload(Request $r): bool
    {
        if (! $r->isMethod('POST')) {
            return false;
        }
        if ($r->path() === 'api/profile/avatar') {
            return true;
        }

        // Update management accepts multipart (direct APK upload) as well as JSON (link).
        return $r->path() === 'api/update-management'
            && str_starts_with(strtolower((string) $r->header('Content-Type')), 'multipart/form-data');
    }
}
