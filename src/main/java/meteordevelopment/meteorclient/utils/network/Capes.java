/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Changed for Brokken Client Utility on 25 December 2026.
 */

package meteordevelopment.meteorclient.utils.network;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/** Upstream downloads donator capes from Meteor's servers here. This client does not. */
public class Capes {
    private Capes() {
    }

    public static void init() {
    }

    public static Identifier get(Player player) {
        return null;
    }
}
