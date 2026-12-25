<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('users', function (Blueprint $t) {
            $t->id();
            $t->string('username')->unique();
            $t->string('password_hash');
            $t->string('key')->nullable()->unique();
            $t->string('role');
            $t->string('status')->default('active');
            $t->dateTime('registered_at')->useCurrent();
            $t->dateTime('expires_at')->nullable();
            $t->unsignedBigInteger('seller_id')->nullable();
            $t->integer('balance')->default(0);
            $t->integer('max_reset')->default(0);
            $t->integer('reset_used')->default(0);
            $t->integer('max_devices')->default(1);
            $t->dateTime('created_at')->useCurrent();
            $t->dateTime('updated_at')->useCurrent();

            $t->foreign('seller_id')->references('id')->on('users')->nullOnDelete();
            $t->index('role');
            $t->index('status');
        });

        $driver = DB::getDriverName();
        if ($driver !== 'sqlite') {
            DB::statement("ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('owner','admin','reseller','member'))");
            DB::statement("ALTER TABLE users ADD CONSTRAINT users_status_check CHECK (status IN ('active','banned'))");
        }

        // Only one owner may ever exist.
        if ($driver === 'sqlite') {
            DB::statement("CREATE UNIQUE INDEX users_single_owner ON users (role) WHERE role = 'owner'");
        } else {
            // MySQL has no partial indexes: a virtual column is 1 for the owner and NULL otherwise;
            // a UNIQUE index allows many NULLs but only one 1.
            DB::statement("ALTER TABLE users ADD COLUMN single_owner_key TINYINT GENERATED ALWAYS AS (CASE WHEN role = 'owner' THEN 1 ELSE NULL END) VIRTUAL, ADD UNIQUE INDEX users_single_owner (single_owner_key)");
        }
    }

    public function down(): void
    {
        Schema::dropIfExists('users');
    }
};
