package gg.fotia.cosmetic.command;

public final class CommandMutationArguments {
    private CommandMutationArguments() {
    }

    public static CosmeticInput parseGrant(String[] args) {
        if (args.length != 5 && args.length != 6) {
            throw new IllegalArgumentException("grant 参数数量无效");
        }
        return new CosmeticInput(
                args[1],
                CommandCosmeticTarget.parse(args[2], args[3]),
                args[4],
                args.length == 6 ? args[5] : null
        );
    }

    public static CosmeticInput parseWithCosmetic(String[] args) {
        if (args.length != 5) {
            throw new IllegalArgumentException("时装管理参数数量无效");
        }
        return new CosmeticInput(
                args[1],
                CommandCosmeticTarget.parse(args[2], args[3]),
                args[4],
                null
        );
    }

    public static TargetInput parseTarget(String[] args) {
        if (args.length != 4) {
            throw new IllegalArgumentException("目标管理参数数量无效");
        }
        return new TargetInput(
                args[1],
                CommandCosmeticTarget.parse(args[2], args[3])
        );
    }

    public record CosmeticInput(
            String player,
            CommandCosmeticTarget target,
            String cosmeticId,
            String option
    ) {
    }

    public record TargetInput(String player, CommandCosmeticTarget target) {
    }
}
