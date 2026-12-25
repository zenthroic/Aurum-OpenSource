<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        // Stored avatar file name (random, under <storage>/avatars/). NULL = no avatar.
        Schema::table('users', function (Blueprint $t) {
            $t->string('avatar', 64)->nullable()->after('devices');
        });
    }

    public function down(): void
    {
        Schema::table('users', function (Blueprint $t) {
            $t->dropColumn('avatar');
        });
    }
};
