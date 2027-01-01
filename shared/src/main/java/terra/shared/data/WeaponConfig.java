package terra.shared.data;

/** Waffe aus {@code data/weapons.json}. Die Stelle in der Liste ist ihre Nummer im Netzwerkformat. */
public record WeaponConfig(String id, AttackConfig attack, AttackConfig special) {
    void validate(PlayerConfig player) {
        GameData.requirePresent("weapons.json: id", id);
        String name = "weapons.json: " + id;
        GameData.requirePresent(name + ".attack", attack);
        GameData.requirePresent(name + ".special", special);
        attack.validate(name + ".attack", player);
        special.validate(name + ".special", player);
    }
}
