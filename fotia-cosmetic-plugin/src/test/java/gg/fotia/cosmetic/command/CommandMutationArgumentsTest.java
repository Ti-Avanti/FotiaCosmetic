package gg.fotia.cosmetic.command;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CommandMutationArgumentsTest {
    @Test
    void parsesGrantOnlyWhenCategoryAndConcreteTypePrecedeTheId() {
        CommandMutationArguments.CosmeticInput input = CommandMutationArguments.parseGrant(new String[]{
                "grant", "Ti_Avanti", "weapon", "trident", "poseidon", "30d"
        });

        assertEquals("Ti_Avanti", input.player());
        assertEquals("weapon:trident", input.target().externalForm());
        assertEquals("poseidon", input.cosmeticId());
        assertEquals("30d", input.option());
    }

    @Test
    void defaultsGrantDurationWhenTheOptionalArgumentIsMissing() {
        CommandMutationArguments.CosmeticInput input = CommandMutationArguments.parseGrant(new String[]{
                "grant", "*", "slot", "back", "dragon_back"
        });

        assertNull(input.option());
    }

    @Test
    void rejectsTheOldIdOnlyMutationSyntax() {
        assertThrows(
                IllegalArgumentException.class,
                () -> CommandMutationArguments.parseWithCosmetic(new String[]{
                        "equip", "Ti_Avanti", "poseidon"
                })
        );
    }

    @Test
    void parsesUnequipWithoutAProductId() {
        CommandMutationArguments.TargetInput input = CommandMutationArguments.parseTarget(new String[]{
                "unequip", "Ti_Avanti", "slot", "back"
        });

        assertEquals("Ti_Avanti", input.player());
        assertEquals("slot:back", input.target().externalForm());
    }
}
