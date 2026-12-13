package ranzplugins.fantasy.managers;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;

/**
 * Optional PacketEvents adapter. PacketEvents classes are only resolved when
 * PacketEventsManager detects an initialized PacketEvents installation.
 * Keep this in a separate class so the plugin can safely start without PE.
 */
public final class PacketEventsEquipmentListener extends PacketListenerAbstract {

    private final PacketEventsManager manager;

    public PacketEventsEquipmentListener(PacketEventsManager manager) {
        super(PacketListenerPriority.NORMAL);
        this.manager = manager;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event == null || manager == null) return;
        try {
            if (event.getPacketType() != PacketType.Play.Server.ENTITY_EQUIPMENT) return;
            WrapperPlayServerEntityEquipment wrapper = new WrapperPlayServerEntityEquipment(event);
            if (manager.isEntityEquipmentHidden(wrapper.getEntityId())) {
                event.setCancelled(true);
            }
        } catch (Throwable ignored) {
            // Never allow optional packet filtering to break a connection.
        }
    }
}
