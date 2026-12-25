<?php

namespace App\Services;

use App\Support\ApiError;

// App start-up check. Order: version format -> update required -> server status -> data.
// Returns ['status' => http code, 'body' => array]; a non-200 result means "rejected, stop".
class AppInit
{
    public function run(array $d): array
    {
        // 1. Input
        $v = $d['app_version'] ?? null;
        if (is_int($v) || is_float($v)) {
            $v = (string) $v;
        }
        if (! is_string($v) || trim($v) === '') {
            throw ApiError::badRequest('App version is required');
        }
        $v = trim($v);
        if (! preg_match(UpdateManagement::VERSION_RE, $v)) {
            throw ApiError::badRequest('Invalid app version');
        }

        $updates = new UpdateManagement();
        $latest = $updates->current();
        $link = Settings::get('update_link', '');
        $link = $link === '' ? null : $link;

        // 2. App older than the latest version -> update required
        if ($updates->compare($v, $latest) < 0) {
            return ['status' => 426, 'body' => [
                'ok' => false,
                'error' => ['code' => 'update_required', 'message' => 'Update required. Please install the latest version.'],
                'latest_version' => $latest,
                'update_link' => $link,
            ]];
        }

        $server = (new ServerControl())->show();
        $app = (new AppManagement())->show();

        // 3. Server status
        $reject = $this->statusError('Server', 'server', $server['server_status'], $server['server_message']);
        if ($reject) {
            return $reject;
        }

        return ['status' => 200, 'body' => [
            'ok' => true,
            'app' => [
                'name' => $app['app_name'],
                'status' => $server['app_status'],
                'message' => $server['app_message'] === '' ? null : $server['app_message'],
            ],
            'server' => ['name' => $server['server_name'], 'status' => $server['server_status']],
            'latest_version' => $latest,
            'update_link' => $link,
        ]];
    }

    private function statusError(string $label, string $code, string $status, string $message = ''): ?array
    {
        if ($status === 'online') {
            return null;
        }
        $msg = trim($message) !== '' ? trim($message)
            : ($status === 'maintenance' ? "{$label} is under maintenance" : "{$label} is offline");

        return ['status' => 503, 'body' => [
            'ok' => false,
            'error' => ['code' => "{$code}_{$status}", 'message' => $msg],
            'status' => $status,
        ]];
    }
}
