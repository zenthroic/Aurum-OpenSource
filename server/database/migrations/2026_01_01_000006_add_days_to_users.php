<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        // Number of days granted to the user. expires_at is no longer set at creation;
        // while expires_at is NULL and days is set, the user is "pending" (days not started yet).
        Schema::table('users', function (Blueprint $t) {
            $t->unsignedInteger('days')->nullable()->after('expires_at');
        });
    }

    public function down(): void
    {
        Schema::table('users', function (Blueprint $t) {
            $t->dropColumn('days');
        });
    }
};
