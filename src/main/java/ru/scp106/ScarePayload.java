package ru.scp106;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** type: 0 - короткая вспышка лица, 1 - скример перед смертью. */
public record ScarePayload(int type, int ticks) implements CustomPayload {
    public static final CustomPayload.Id<ScarePayload> ID =
            new CustomPayload.Id<>(Identifier.of(Scp106Mod.MOD_ID, "scare"));
    public static final PacketCodec<RegistryByteBuf, ScarePayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, ScarePayload::type,
            PacketCodecs.VAR_INT, ScarePayload::ticks,
            ScarePayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
