<?php

namespace App\Http\Controllers;

use App\Services\AppInit;
use App\Services\AppLogin;
use App\Services\Clearance;
use App\Support\ApiError;
use App\Support\RateLimiter;
use App\Support\Util;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\BinaryFileResponse;

// Stateless endpoints for the Android app.
class AppController extends Controller
{
    // POST /endpoint/init  { "app_version": "1.2.0" }
    public function init(Request $r): JsonResponse
    {
        $out = (new AppInit())->run($r->attributes->get('body', []));
        $response = response()->json($out['body'], $out['status']);
        if ($out['status'] !== 200) {
            $response->headers->set('Connection', 'close'); // rejected: close right away
        }

        return $response;
    }

    // POST /endpoint/login
    public function login(Request $r): JsonResponse
    {
        $limiter = new RateLimiter('applogin', 8, 15 * 60);
        $ip = Util::clientIp($r);
        if ($limiter->blocked($ip)) {
            throw ApiError::tooMany('Too many attempts. Try again later.');
        }

        try {
            $result = (new AppLogin())->attempt($r->attributes->get('body', []));
        } catch (ApiError $e) {
            if ($e->errorCode === 'invalid_credentials') {
                $limiter->recordFailure($ip);
            }
            throw $e;
        }

        $limiter->clear($ip);

        return response()->json($result);
    }

    // POST /endpoint/clearance  { "device_time": "<ISO-8601>", "device_id": "...", "username": "..." }
    // Called by the app when the socket connects and every 10 minutes while connected. Logged date-wise (see Clearance).
    public function clearance(Request $r): JsonResponse
    {
        $body = $r->attributes->get('body', []);
        $ip = Util::clientIp($r);
        $dev = is_string($body['device_id'] ?? null) ? mb_substr(trim($body['device_id']), 0, 128) : '';
        $flood = new RateLimiter('clearance', 600, 10 * 60);       // per IP: stops log flooding
        $perDevice = new RateLimiter('clearance_dev', 20, 10 * 60); // per IP + device: shared mobile IPs do not lock each other out
        $devKey = $ip.'|'.$dev;
        if ($flood->blocked($ip) || $perDevice->blocked($devKey)) {
            throw ApiError::tooMany('Too many requests. Try again later.');
        }
        $flood->recordFailure($ip); // counts every call (the class only stores timestamps)
        $perDevice->recordFailure($devKey);

        return response()->json((new Clearance())->check($body, $ip));
    }

}
