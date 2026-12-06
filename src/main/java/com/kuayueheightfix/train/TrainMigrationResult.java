package com.kuayueheightfix.train;

/**
 * 列车迁移校验结果。
 *
 * <p>迁移流程采用「先校验、后执行」的事务式设计：在修改任何数据前先通过
 * {@link TrainMigrationValidator} 做完整校验，失败则直接返回拒绝原因，
 * 不触碰原列车与轨道图，从而保证失败时原状态不变。</p>
 */
public record TrainMigrationResult(boolean success, String message) {

    public static TrainMigrationResult ok(String message) {
        return new TrainMigrationResult(true, message);
    }

    public static TrainMigrationResult fail(String message) {
        return new TrainMigrationResult(false, message);
    }
}
