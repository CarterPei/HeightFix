package com.hexieheightfix.train;

public record TrainMigrationResult(boolean success, String message) {

    public static TrainMigrationResult ok(String message) {
        return new TrainMigrationResult(true, message);
    }

    public static TrainMigrationResult fail(String message) {
        return new TrainMigrationResult(false, message);
    }
}
