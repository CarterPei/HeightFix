package com.kuayueheightfix.compat;

/** 纯逻辑测试：不加载 Minecraft，直接验证轨道族判定。 */
public final class TrackFamilyTest {

    private static int failures;

    public static void main(String[] args) {
        expect("kuayue", "kuayue", TrackFamily.KUAYUE);
        expect("hexie", "kuayue", TrackFamily.HEXIE);
        expect("create", "kuayue", TrackFamily.CREATE);
        expect("railways", "kuayue", TrackFamily.OTHER);
        expect("kuayue", "mytracks", TrackFamily.OTHER);
        expect("mytracks", "mytracks", TrackFamily.KUAYUE);
        expect(null, "kuayue", TrackFamily.UNKNOWN);
        expect("", "kuayue", TrackFamily.UNKNOWN);
        expect("kuayue", null, TrackFamily.OTHER);
        expect(null, null, TrackFamily.UNKNOWN);

        if (failures > 0) {
            System.out.println("FAILED: " + failures);
            System.exit(1);
        }
        System.out.println("TrackFamilyTest: 全部通过");
    }

    private static void expect(String namespace, String target, TrackFamily expected) {
        TrackFamily actual = TrackFamily.ofNamespace(namespace, target);
        if (actual != expected) {
            failures++;
            System.out.printf("  FAIL namespace=%s target=%s 期望 %s 实际 %s%n", namespace, target, expected, actual);
        } else {
            System.out.printf("  ok   namespace=%-9s target=%-9s -> %s%n", namespace, target, actual);
        }
    }

    private TrackFamilyTest() {
    }
}
