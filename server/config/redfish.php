<?php

return [
    'owner_username' => env('OWNER_USERNAME'),
    'owner_password' => env('OWNER_PASSWORD'),
    'trust_proxy' => filter_var(env('TRUST_PROXY', false), FILTER_VALIDATE_BOOLEAN),
    'storage_dir' => env('FILE_STORAGE_PATH') ?: storage_path('app/uploads'),
    // Date-wise clearance logs (one file per day: YYYY-MM-DD.log).
    'clearance_log_dir' => env('CLEARANCE_LOG_DIR') ?: storage_path('logs/clearance'),
    'json_body_limit' => 1024 * 1024,
    'max_file_size' => 100 * 1024 * 1024,
];
