package ca.devmesh.seerrtv.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleRequestTierTest {

    @Test
    fun onlyFourKRequestable_isFourK() {
        // HD available or already requested, 4K still open: the single button is the 4K request.
        assertTrue(isSingleRequestFourK(regularTier = null, fourKTier = TierState.REQUEST))
        assertTrue(isSingleRequestFourK(regularTier = null, fourKTier = TierState.REQUEST_MORE))
    }

    @Test
    fun hdRequestable_isHd() {
        assertFalse(isSingleRequestFourK(regularTier = TierState.REQUEST, fourKTier = null))
        assertFalse(isSingleRequestFourK(regularTier = TierState.REQUEST_MORE, fourKTier = TierState.REQUEST))
        assertFalse(isSingleRequestFourK(regularTier = null, fourKTier = null))
    }
}
