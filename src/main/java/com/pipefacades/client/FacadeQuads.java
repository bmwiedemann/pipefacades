package com.pipefacades.client;

import com.pipefacades.PipeFacades;
import com.pipefacades.facade.FacadeShapes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds the quads of facade plates out of the model of the block a facade looks like, and remembers them.
 * A plate is a thin box; each of its faces shows the part of the block's face that lies there, so that
 * facades next to each other join up the way the blocks themselves would.
 */
public final class FacadeQuads {
    /**
     * Index of the list of quads that no neighbouring block can hide.
     */
    public static final int UNCULLED = 6;
    private static final int SKIP = -1;
    private static final long SEED = 42L;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final FaceBakery BAKERY = new FaceBakery();
    private static final ResourceLocation MODEL_NAME = new ResourceLocation(PipeFacades.MODID, "facade");

    private static final ConcurrentHashMap<Key, Plate> PLATES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<BlockState, ChunkRenderTypeSet> RENDER_TYPES = new ConcurrentHashMap<>();

    private FacadeQuads() {
    }

    private record Key(BlockState facade, Direction side, int mask, int tint) {
    }

    /**
     * The quads of one plate, by render type; each entry holds seven lists: one per direction a neighbour can hide, then {@link #UNCULLED}.
     */
    public record Plate(Map<RenderType, List<BakedQuad>[]> quads) {
        public List<BakedQuad> get(RenderType renderType, int list) {
            List<BakedQuad>[] lists = this.quads.get(renderType);
            return lists == null ? List.of() : lists[list];
        }
    }

    public static void clear() {
        PLATES.clear();
        RENDER_TYPES.clear();
    }

    public static ChunkRenderTypeSet renderTypes(BlockState facade) {
        ChunkRenderTypeSet types = RENDER_TYPES.get(facade);
        if (types == null) {
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
            types = model.getRenderTypes(facade, RandomSource.create(SEED), ModelData.EMPTY);
            RENDER_TYPES.put(facade, types);
        }
        return types;
    }

    /**
     * The plate on one side of a block.
     *
     * @param mask all covered sides of that block: plates give way to each other at the edges
     * @param tint the colour for tinted faces such as grass, or -1
     */
    public static Plate plate(BlockState facade, Direction side, int mask, int tint) {
        Key key = new Key(facade, side, mask, tint);
        Plate plate = PLATES.get(key);
        if (plate == null) {
            float[] box = FacadeShapes.plateBox(side, mask);
            int[] lists = new int[DIRECTIONS.length];
            for (Direction face : DIRECTIONS) {
                lists[face.get3DDataValue()] = listFor(face, box, side);
            }
            plate = new Plate(bakeBox(facade, box, lists, tint));
            PLATES.put(key, plate);
        }
        return plate;
    }

    /**
     * Where a face of a plate belongs: faces on the outside of the block space can be hidden by the neighbour there,
     * the face towards the pipe never, and faces that touch another plate are not drawn at all.
     */
    private static int listFor(Direction face, float[] box, Direction side) {
        float plane = switch (face) {
            case DOWN -> box[1];
            case UP -> box[4];
            case NORTH -> box[2];
            case SOUTH -> box[5];
            case WEST -> box[0];
            case EAST -> box[3];
        };
        boolean outside = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? plane >= 16 : plane <= 0;
        if (outside) return face.get3DDataValue();
        return face == side.getOpposite() ? UNCULLED : SKIP;
    }

    /**
     * Bakes a box that looks like a slice of the given block.
     *
     * @param box   {@code {x0, y0, z0, x1, y1, z1}} in pixels
     * @param lists for each face of the box the list its quads go to, or -1 to leave the face out
     */
    public static Map<RenderType, List<BakedQuad>[]> bakeBox(BlockState facade, float[] box, int[] lists, int tint) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
        RandomSource random = RandomSource.create(SEED);
        Map<RenderType, List<BakedQuad>[]> result = new IdentityHashMap<>();
        boolean[] drawn = new boolean[DIRECTIONS.length];
        RenderType first = null;
        for (RenderType renderType : renderTypes(facade)) {
            if (first == null) first = renderType;
            List<BakedQuad>[] quads = newLists();
            result.put(renderType, quads);
            for (Direction face : DIRECTIONS) {
                int list = lists[face.get3DDataValue()];
                if (list == SKIP) continue;
                random.setSeed(SEED);
                List<BakedQuad> source = model.getQuads(facade, face, random, ModelData.EMPTY, renderType);
                if (source.isEmpty()) {
                    // models that do not say which neighbour hides a face
                    random.setSeed(SEED);
                    source = model.getQuads(facade, null, random, ModelData.EMPTY, renderType).stream().filter(quad -> quad.getDirection() == face).toList();
                }
                for (BakedQuad quad : source) {
                    quads[list].add(bakeFace(box, face, quad.getSprite(), quad.isTinted() ? tint : -1, quad.isShade()));
                    drawn[face.get3DDataValue()] = true;
                }
            }
        }
        // a face the model has nothing for still must not be a hole
        if (first == null) {
            first = RenderType.solid();
            result.put(first, newLists());
        }
        for (Direction face : DIRECTIONS) {
            int list = lists[face.get3DDataValue()];
            if (list != SKIP && !drawn[face.get3DDataValue()]) {
                result.get(first)[list].add(bakeFace(box, face, model.getParticleIcon(ModelData.EMPTY), -1, true));
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static List<BakedQuad>[] newLists() {
        List<BakedQuad>[] lists = new List[UNCULLED + 1];
        for (int i = 0; i < lists.length; i++) {
            lists[i] = new ArrayList<>(2);
        }
        return lists;
    }

    private static BakedQuad bakeFace(float[] box, Direction face, TextureAtlasSprite sprite, int tint, boolean shade) {
        BlockElementFace elementFace = new BlockElementFace(null, -1, "", new BlockFaceUV(uv(face, box), 0));
        BakedQuad quad = BAKERY.bakeQuad(new Vector3f(box[0], box[1], box[2]), new Vector3f(box[3], box[4], box[5]),
                elementFace, sprite, face, BlockModelRotation.X0_Y0, null, shade, MODEL_NAME);
        if (tint != -1) {
            // The quad is drawn as part of the pipe, whose colours know nothing of this block: put the colour into the vertices.
            int abgr = 0xFF000000 | (tint & 0xFF) << 16 | (tint & 0xFF00) | (tint >> 16 & 0xFF);
            int[] vertices = quad.getVertices();
            int stride = vertices.length / 4;
            for (int vertex = 0; vertex < 4; vertex++) {
                vertices[vertex * stride + 3] = abgr;
            }
        }
        return quad;
    }

    /**
     * The part of a 16x16 texture that a face of the box shows, the same way a block model without explicit UVs does it.
     */
    private static float[] uv(Direction face, float[] box) {
        float x0 = box[0], y0 = box[1], z0 = box[2], x1 = box[3], y1 = box[4], z1 = box[5];
        return switch (face) {
            case DOWN -> new float[]{x0, 16 - z1, x1, 16 - z0};
            case UP -> new float[]{x0, z0, x1, z1};
            case NORTH -> new float[]{16 - x1, 16 - y1, 16 - x0, 16 - y0};
            case SOUTH -> new float[]{x0, 16 - y1, x1, 16 - y0};
            case WEST -> new float[]{z0, 16 - y1, z1, 16 - y0};
            case EAST -> new float[]{16 - z1, 16 - y1, 16 - z0, 16 - y0};
        };
    }
}
