// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.client;

import net.minecraft.client.resources.model.BakedModel;

import java.util.concurrent.ConcurrentHashMap;

/**
 * One wrapper per model of a facadable block.
 */
public final class FacadeModels {
    private static final ConcurrentHashMap<BakedModel, FacadeBakedModel> WRAPPED = new ConcurrentHashMap<>();

    private FacadeModels() {
    }

    public static BakedModel wrap(BakedModel model) {
        if (model instanceof FacadeBakedModel) return model;
        FacadeBakedModel wrapped = WRAPPED.get(model);
        return wrapped != null ? wrapped : WRAPPED.computeIfAbsent(model, FacadeBakedModel::new);
    }

    /**
     * After a resource reload none of the old models is in use any more.
     */
    public static void clear() {
        WRAPPED.clear();
        FacadeQuads.clear();
    }
}
