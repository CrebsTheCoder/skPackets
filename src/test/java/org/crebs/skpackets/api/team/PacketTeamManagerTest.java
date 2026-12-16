package org.crebs.skpackets.api.team;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.TeamMode;
import org.crebs.skpackets.elements.team.PacketTeam;
import org.crebs.skpackets.support.PacketEventsTestBootstrap;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PacketTeamManagerTest {
    @Test
    void retryTeamUpdate() {
        PacketEventsTestBootstrap.initialize();
        var manager = new PacketTeamManager();
        var viewer = UUID.randomUUID();
        var team = new PacketTeam("miners");
        var replacement = new PacketTeam("miners");
        team.setPlayers(List.of("Jake"));
        replacement.setPlayers(List.of("Equip"));

        manager.send(viewer, team, packet -> assertEquals(TeamMode.CREATE, packet.getTeamMode()));
        var sent = new ArrayList<TeamMode>();
        assertThrows(IllegalStateException.class, () -> manager.send(viewer, replacement, packet -> {
            if (packet.getTeamMode() == TeamMode.ADD_ENTITIES) throw new IllegalStateException();
            sent.add(packet.getTeamMode());
        }));
        assertEquals(List.of(TeamMode.UPDATE, TeamMode.REMOVE_ENTITIES), sent);

        var retry = new ArrayList<WrapperPlayServerTeams>();
        manager.send(viewer, replacement, retry::add);
        assertEquals(List.of(TeamMode.UPDATE, TeamMode.ADD_ENTITIES),
                retry.stream().map(WrapperPlayServerTeams::getTeamMode).toList());
        assertEquals(List.of("Equip"), retry.getLast().getPlayers());
    }
}
