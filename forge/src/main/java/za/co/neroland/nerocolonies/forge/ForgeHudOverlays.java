package za.co.neroland.nerocolonies.forge;

//? if >=1.20.5 {
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
//? if >=1.21.6 {
import net.minecraftforge.eventbus.api.bus.BusGroup;
//?} else {
/*import net.minecraftforge.eventbus.api.IEventBus;
*///?}

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.ClientNeedsHud;

/** Only this class names the overlay event, so the client setup links on every Forge build. */
final class ForgeHudOverlays {

    static final String EVENT_CLASS = "net.minecraftforge.client.event.AddGuiOverlayLayersEvent";

    private ForgeHudOverlays() {
    }

    //? if >=1.21.6 {
    static void register(BusGroup modBusGroup) {
    //?} else {
    /*static void register(IEventBus modBusGroup) {
    *///?}
        Identifier id = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_needs");
        //? if >=1.21.9 {
        AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw().add(id,
                (g, delta) -> ClientNeedsHud.render(g)));
        //?} else if >=1.21.6 {
        /*AddGuiOverlayLayersEvent.getBus(modBusGroup).addListener(event -> event.getLayeredDraw().add(id,
                (g, delta) -> ClientNeedsHud.render(g)));
        *///?} else {
        /*modBusGroup.addListener((AddGuiOverlayLayersEvent event) -> event.getLayeredDraw().add(id,
                (g, delta) -> ClientNeedsHud.render(g)));
        *///?}
    }
}
//?}
