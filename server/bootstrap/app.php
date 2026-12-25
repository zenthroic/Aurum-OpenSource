<?php

use App\Http\Middleware\ApiGuard;
use App\Http\Middleware\RequireRole;
use App\Support\ApiError;
use Illuminate\Foundation\Application;
use Illuminate\Foundation\Configuration\Exceptions;
use Illuminate\Foundation\Configuration\Middleware;
use Illuminate\Http\Request;
use Illuminate\Routing\Exceptions\InvalidSignatureException;
use Symfony\Component\HttpKernel\Exception\HttpExceptionInterface;

return Application::configure(basePath: dirname(__DIR__))
    ->withRouting(
        web: __DIR__.'/../routes/web.php',
        commands: __DIR__.'/../routes/console.php',
    )
    ->withMiddleware(function (Middleware $middleware) {
        // CSRF is covered by the JSON content-type / X-Requested-With guards + SameSite=Lax.
        $middleware->validateCsrfTokens(except: ['api/*', 'endpoint/*']);
        $middleware->alias(['role' => RequireRole::class, 'apiguard' => ApiGuard::class]);
    })
    ->withExceptions(function (Exceptions $exceptions) {
        $exceptions->shouldRenderJsonWhen(fn (Request $r) => $r->is('api/*', 'endpoint/*'));
        $exceptions->render(function (Throwable $e, Request $r) {
            if (! $r->is('api/*', 'endpoint/*')) {
                return null;
            }
            if ($e instanceof ApiError) {
                $error = $e;
            } elseif ($e instanceof InvalidSignatureException) {
                $error = ApiError::forbidden('Link is invalid or expired');
            } elseif ($e instanceof HttpExceptionInterface && in_array($e->getStatusCode(), [404, 405])) {
                $error = ApiError::notFound('Route not found');
            } else {
                report($e);
                $error = new ApiError(500, 'internal_error', 'Something went wrong');
            }

            $response = ApiError::respond($error);
            if ($r->is('endpoint/*')) {
                // App endpoints: close the connection right after a rejection.
                $response->headers->add(['Connection' => 'close', 'Cache-Control' => 'no-store']);
            }

            return $response;
        });
    })->create();
