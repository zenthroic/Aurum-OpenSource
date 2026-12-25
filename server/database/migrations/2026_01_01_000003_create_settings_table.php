<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        // Generic key/value store for single-record app settings.
        Schema::create('settings', function (Blueprint $t) {
            $t->string('key')->primary();
            $t->text('value'); // MySQL TEXT cannot have a default; Settings::set always supplies it
            $t->dateTime('updated_at')->useCurrent();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('settings');
    }
};
