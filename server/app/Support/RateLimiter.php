<?php

namespace App\Support;

use Illuminate\Support\Facades\Cache;

// Failed-attempt limiter backed by the cache (works across PHP-FPM processes).
class RateLimiter
{
    public function __construct(private string $name, private int $max, private int $window) {}

    private function k(string $key): string { return "rl:{$this->name}:".sha1($key); }

    private function hits(string $key): array
    {
        $cut = time() - $this->window;

        return array_values(array_filter(Cache::get($this->k($key), []), fn ($t) => $t >= $cut));
    }

    public function blocked(string $key): bool
    {
        return count($this->hits($key)) >= $this->max;
    }

    public function recordFailure(string $key): void
    {
        $h = $this->hits($key);
        $h[] = time();
        Cache::put($this->k($key), $h, $this->window);
    }

    public function clear(string $key): void
    {
        Cache::forget($this->k($key));
    }
}
