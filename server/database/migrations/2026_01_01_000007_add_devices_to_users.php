<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        // Free-form, potentially long list of the user's devices (MEDIUMTEXT = up to 16 MB).
        Schema::table('users', function (Blueprint $t) {
            $t->mediumText('devices')->nullable()->after('max_devices');
        });
    }

    public function down(): void
    {
        Schema::table('users', function (Blueprint $t) {
            $t->dropColumn('devices');
        });
    }
};
