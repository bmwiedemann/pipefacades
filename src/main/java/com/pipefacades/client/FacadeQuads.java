// SPDX-License-Identifier: GPL-2.0-or-later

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
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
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
 * A plate that a pipe passes through is a frame around the opening instead.
 */
public final class FacadeQuads {
    /**
     * Index of the list of quads that no neighbouring block can hide.
     * The lists before it hold the faces on the outside of the block space, by the direction they look in.
     */
    public static final int UNCULLED = 6;
    private static final int SKIP = -1;
    private static final float EPSILON = 1.0E-3F;
    private static final long SEED = 42L;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final FaceBakery BAKERY = new FaceBakery();
    private static final ResourceLocation MODEL_NAME = new ResourceLocation(PipeFacades.MODID, "facade");

    private static final ConcurrentHashMap<Key, Plate> PLATES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<BlockState, ChunkRenderTypeSet> RENDER_TYPES = new ConcurrentHashMap<>();

    private FacadeQuads() {
    }

    private record Key(BlockState facade, Direction side, int mask, int tint, @Nullable Opening opening) {
    }

    /**
     * The hole in a plate that a pipe passes through, in pixels; along the axis of the plate's side it has no meaning.
     */
    public record Opening(float x0, float y0, float z0, float x1, float y1, float z1) {
        public static Opening of(AABB box) {
            return new Opening((float) box.minX * 16, (float) box.minY * 16, (float) box.minZ * 16,
                    (float) box.maxX * 16, (float) box.maxY * 16, (float) box.maxZ * 16);
        }

        public float min(int axis) {
            return axis == 0 ? this.x0 : axis == 1 ? this.y0 : this.z0;
        }

        public float max(int axis) {
            return axis == 0 ? this.x1 : axis == 1 ? this.y1 : this.z1;
        }
    }

    /**
     * One face of a box, and the list its quads go to.
     */
    private record Face(float[] box, Direction face, int list) {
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
     * @param mask    all covered sides of that block: plates give way to each other at the edges
     * @param tint    the colour for tinted faces such as grass, or -1
     * @param opening where a pipe passes through the plate, or null
     */
    public static Plate plate(BlockState facade, Direction side, int mask, int tint, @Nullable Opening opening) {
        Key key = new Key(facade, side, mask, tint, opening);
        Plate plate = PLATES.get(key);
        if (plate == null) {
            float[] box = FacadeShapes.plateBox(side, mask);
            List<Face> faces = new ArrayList<>();
            float[] hole = opening == null ? null : holeIn(box, side, opening);
            if (hole == null) {
                addPart(faces, box, box, side);
            } else {
                addFrame(faces, box, hole, side);
            }
            plate = new Plate(bake(facade, faces, tint));
            PLATES.put(key, plate);
        }
        return plate;
    }

    /**
     * The part of the opening that lies in the plate, as {@code {min, min, max, max}} on the two axes across the plate, or null if there is none.
     */
    @Nullable
    private static float[] holeIn(float[] box, Direction side, Opening opening) {
        int axis = side.getAxis().ordinal();
        int first = axis == 0 ? 1 : 0;
        int second = axis == 2 ? 1 : 2;
        float min1 = Math.max(opening.min(first), box[first]);
        float max1 = Math.min(opening.max(first), box[first + 3]);
        float min2 = Math.max(opening.min(second), box[second]);
        float max2 = Math.min(opening.max(second), box[second + 3]);
        if (max1 - min1 < EPSILON || max2 - min2 < EPSILON) return null;
        return new float[]{min1, min2, max1, max2};
    }

    /**
     * A plate with a hole: up to four strips around it, and the four walls of the hole.
     */
    private static void addFrame(List<Face> faces, float[] box, float[] hole, Direction side) {
        int axis = side.getAxis().ordinal();
        int first = axis == 0 ? 1 : 0;
        int second = axis == 2 ? 1 : 2;
        Direction.Axis firstAxis = Direction.Axis.values()[first];
        Direction.Axis secondAxis = Direction.Axis.values()[second];

        // two strips over the whole width, before and after the hole
        if (hole[0] - box[first] > EPSILON) {
            float[] strip = box.clone();
            strip[first + 3] = hole[0];
            addPart(faces, strip, box, side);
            faces.add(new Face(wall(strip, second, hole[1], hole[3]), Direction.fromAxisAndDirection(firstAxis, Direction.AxisDirection.POSITIVE), UNCULLED));
        }
        if (box[first + 3] - hole[2] > EPSILON) {
            float[] strip = box.clone();
            strip[first] = hole[2];
            addPart(faces, strip, box, side);
            faces.add(new Face(wall(strip, second, hole[1], hole[3]), Direction.fromAxisAndDirection(firstAxis, Direction.AxisDirection.NEGATIVE), UNCULLED));
        }
        // two strips as wide as the hole, on its other two sides
        if (hole[1] - box[second] > EPSILON) {
            float[] strip = box.clone();
            strip[first] = hole[0];
            strip[first + 3] = hole[2];
            strip[second + 3] = hole[1];
            addPart(faces, strip, box, side);
            faces.add(new Face(strip, Direction.fromAxisAndDirection(secondAxis, Direction.AxisDirection.POSITIVE), UNCULLED));
        }
        if (box[second + 3] - hole[3] > EPSILON) {
            float[] strip = box.clone();
            strip[first] = hole[0];
            strip[first + 3] = hole[2];
            strip[second] = hole[3];
            addPart(faces, strip, box, side);
            faces.add(new Face(strip, Direction.fromAxisAndDirection(secondAxis, Direction.AxisDirection.NEGATIVE), UNCULLED));
        }
    }

    /**
     * The given box, cut down on one axis to the part that borders the hole.
     */
    private static float[] wall(float[] strip, int axis, float min, float max) {
        float[] wall = strip.clone();
        wall[axis] = min;
        wall[axis + 3] = max;
        return wall;
    }

    /**
     * Adds the faces of a part of a plate that lie on the surface of the whole plate.
     * Faces on the outside of the block space can be hidden by the neighbour there, the face towards the pipe never,
     * and faces that touch another plate are not drawn at all.
     */
    private static void addPart(List<Face> faces, float[] part, float[] whole, Direction side) {
        for (Direction face : DIRECTIONS) {
            int index = face.getAxis().ordinal() + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 3 : 0);
            float plane = part[index];
            if (Math.abs(plane - whole[index]) > EPSILON) continue;
            boolean outside = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? plane >= 16 : plane <= 0;
            if (outside) {
                faces.add(new Face(part, face, face.get3DDataValue()));
            } else if (face == side.getOpposite()) {
                faces.add(new Face(part, face, UNCULLED));
            }
        }
    }

    /**
     * Bakes a box that looks like a slice of the given block.
     *
     * @param box   {@code {x0, y0, z0, x1, y1, z1}} in pixels
     * @param lists for each face of the box the list its quads go to, or -1 to leave the face out
     */
    public static Map<RenderType, List<BakedQuad>[]> bakeBox(BlockState facade, float[] box, int[] lists, int tint) {
        List<Face> faces = new ArrayList<>(DIRECTIONS.length);
        for (Direction face : DIRECTIONS) {
            int list = lists[face.get3DDataValue()];
            if (list != SKIP) faces.add(new Face(box, face, list));
        }
        return bake(facade, faces, tint);
    }

    private static Map<RenderType, List<BakedQuad>[]> bake(BlockState facade, List<Face> faces, int tint) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
        RandomSource random = RandomSource.create(SEED);
        Map<RenderType, List<BakedQuad>[]> result = new IdentityHashMap<>();
        boolean[] drawn = new boolean[DIRECTIONS.length];
        RenderType first = null;
        for (RenderType renderType : renderTypes(facade)) {
            if (first == null) first = renderType;
            List<BakedQuad>[] quads = newLists();
            result.put(renderType, quads);
            for (Direction direction : DIRECTIONS) {
                List<BakedQuad> source = null;
                for (Face face : faces) {
                    if (face.face() != direction) continue;
                    if (source == null) source = sourceQuads(model, facade, direction, random, renderType);
                    for (BakedQuad quad : source) {
                        quads[face.list()].add(bakeFace(face.box(), direction, quad.getSprite(), quad.isTinted() ? tint : -1, quad.isShade()));
                        drawn[direction.get3DDataValue()] = true;
                    }
                }
            }
        }
        // a face the model has nothing for still must not be a hole
        if (first == null) {
            first = RenderType.solid();
            result.put(first, newLists());
        }
        for (Face face : faces) {
            if (!drawn[face.face().get3DDataValue()]) {
                result.get(first)[face.list()].add(bakeFace(face.box(), face.face(), model.getParticleIcon(ModelData.EMPTY), -1, true));
            }
        }
        return result;
    }

    private static List<BakedQuad> sourceQuads(BakedModel model, BlockState facade, Direction face, RandomSource random, RenderType renderType) {
        random.setSeed(SEED);
        List<BakedQuad> source = model.getQuads(facade, face, random, ModelData.EMPTY, renderType);
        if (source.isEmpty()) {
            // models that do not say which neighbour hides a face
            random.setSeed(SEED);
            source = model.getQuads(facade, null, random, ModelData.EMPTY, renderType).stream().filter(quad -> quad.getDirection() == face).toList();
        }
        return source;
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
