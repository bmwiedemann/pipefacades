// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.duck;

import com.pipefacades.facade.FacadeStore;
import org.jetbrains.annotations.Nullable;

/**
 * Added to every level: the facades in it.
 */
public interface FacadeStoreHolder {
    @Nullable
    FacadeStore pipefacades$getStore();

    void pipefacades$setStore(@Nullable FacadeStore store);
}
