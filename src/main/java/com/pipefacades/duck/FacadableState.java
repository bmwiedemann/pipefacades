// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.duck;

/**
 * Added to every block state: whether facades can be attached to it.
 * A plain field, so that the check costs next to nothing where shapes are looked up.
 */
public interface FacadableState {
    boolean pipefacades$isFacadable();

    void pipefacades$setFacadable(boolean facadable);
}
