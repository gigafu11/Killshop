package com.killshop;

import net.minecraftforge.fml.common.Mod;

@Mod(KillShopMod.MODID)
public class KillShopMod {
    public static final String MODID = "killshop";

    public KillShopMod() {
        Network.register();
    }
}
