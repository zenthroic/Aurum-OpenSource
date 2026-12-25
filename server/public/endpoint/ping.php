<?php
// Backend-only ping endpoint for apps. No frontend, no framework, no DB.
// GET/HEAD/POST /endpoint/ping  ->  {"ok":true,"status":"online","time":...}

header('Content-Type: application/json; charset=UTF-8');
header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');
header('X-Content-Type-Options: nosniff');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, HEAD, POST, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Authorization');

$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';

if ($method === 'OPTIONS') {
    http_response_code(204);
    exit;
}

if (!in_array($method, ['GET', 'HEAD', 'POST'], true)) {
    http_response_code(405);
    header('Allow: GET, HEAD, POST, OPTIONS');
    echo json_encode(['ok' => false, 'error' => 'method_not_allowed']);
    exit;
}

if ($method === 'HEAD') {
    exit;
}

echo json_encode([
    'ok'     => true,
    'status' => 'online',
    'time'   => time(),
    'iso'    => gmdate('c'),
], JSON_UNESCAPED_SLASHES);
