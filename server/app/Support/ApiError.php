<?php

namespace App\Support;

use Exception;
use Illuminate\Http\JsonResponse;

// Every API error is rendered as { "error": { "code", "message", "details"? } }
class ApiError extends Exception
{
    public function __construct(
        public int $status,
        public string $errorCode,
        string $message,
        public ?array $details = null,
    ) {
        parent::__construct($message);
    }

    public function toArray(): array
    {
        $body = ['code' => $this->errorCode, 'message' => $this->getMessage()];
        if ($this->details !== null) {
            $body['details'] = (object) $this->details;
        }

        return ['error' => $body];
    }

    public static function respond(self $e): JsonResponse
    {
        return response()->json($e->toArray(), $e->status);
    }

    public static function badRequest(string $m = 'Bad request', ?array $d = null): self { return new self(400, 'bad_request', $m, $d); }
    public static function validation(string $m = 'Validation failed', ?array $d = null): self { return new self(422, 'validation_failed', $m, $d); }
    public static function unauthorized(string $m = 'Authentication required'): self { return new self(401, 'unauthorized', $m); }
    public static function forbidden(string $m = 'You do not have permission to do this'): self { return new self(403, 'forbidden', $m); }
    public static function notFound(string $m = 'Not found'): self { return new self(404, 'not_found', $m); }
    public static function tooLarge(string $m = 'Request is too large'): self { return new self(413, 'file_too_large', $m); }
    public static function tooMany(string $m = 'Too many attempts. Try again later.'): self { return new self(429, 'rate_limited', $m); }
}
