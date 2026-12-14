package ranzplugins.fantasy.managers;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The only class that touches PacketEvents, and it is loaded only when that plugin is enabled.
 * It blanks outgoing equipment packets for transformed players.
 */
final class PacketEventsHook extends PacketListenerAbstract {
    private final Set<Integer> hidden;
    private PacketListenerCommon registration;

    private PacketEventsHook(Set<Integer> hidden) {
        super(PacketListenerPriority.NORMAL);
        this.hidden = hidden;
    }

    static PacketEventsHook register(Set<Integer> hidden) {
        PacketEventsHook hook = new PacketEventsHook(hidden);
        hook.registration = PacketEvents.getAPI().getEventManager().registerListener(hook);
        return hook;
    }

    void unregister() {
        if (PacketEvents.getAPI() != null && registration != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(registration);
        }
    }

    // Runs on a network thread: only reads the concurrent set.
    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.ENTITY_EQUIPMENT) return;
        WrapperPlayServerEntityEquipment packet = new WrapperPlayServerEntityEquipment(event);
        if (!hidden.contains(packet.getEntityId())) return;
        List<Equipment> empty = new ArrayList<>();
        for (Equipment equipment : packet.getEquipment()) {
            empty.add(new Equipment(equipment.getSlot(), ItemStack.EMPTY));
        }
        packet.setEquipment(empty);
        event.markForReEncode(true);
    }
}
