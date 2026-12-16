package com.example

import com.example.career.CareerRepository
import com.example.career.CareerTransactionResult
import com.example.core.AIDifficulty
import com.example.model.ClubIdentity
import com.example.model.Formation
import com.example.model.StadiumSection
import com.example.save.SaveLoadResult
import com.example.save.SaveManager
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CareerAndSaveSystemTest {

    @Test
    fun `new career generates 16 balanced players and valid league schedule`() {
        val save = CareerRepository.createNewCareer(ClubIdentity("Test United", "TST"), seed = 101L)
        assertEquals(16, save.playerClub.squad.size)
        assertEquals(11, save.playerClub.startingPlayers().size)
        assertEquals(5, save.playerClub.benchPlayers().size)
        assertTrue(save.playerClub.squad.all { it.overallRating in 55..95 })
        assertEquals(8, save.league.standings.size)
        assertTrue(save.league.fixtures.isNotEmpty())
    }

    @Test
    fun `transfer market validates funds, prevents duplicates, and updates squad`() {
        var save = CareerRepository.createNewCareer(ClubIdentity("Metro FC", "MTR"), seed = 202L)
        val affordableListing = save.transferMarket.listings.minBy { it.priceCoins }
        val startCoins = save.economy.coins

        if (startCoins >= affordableListing.priceCoins) {
            val res = CareerRepository.buyPlayer(save, affordableListing)
            assertTrue(res is CareerTransactionResult.Success)
            save = (res as CareerTransactionResult.Success).updatedSave
            assertEquals(startCoins - affordableListing.priceCoins, save.economy.coins)
            assertEquals(17, save.playerClub.squad.size)

            // Duplicate prevention
            val dupRes = CareerRepository.buyPlayer(save, affordableListing)
            assertTrue(dupRes is CareerTransactionResult.Failure)
        }

        // Insufficient funds check
        val brokeSave = save.copy(economy = save.economy.copy(coins = 10))
        val expensive = save.transferMarket.listings.first()
        val failRes = CareerRepository.buyPlayer(brokeSave, expensive)
        assertTrue(failRes is CareerTransactionResult.Failure)
    }

    @Test
    fun `stadium upgrades increase capacity and match income`() {
        val save = CareerRepository.createNewCareer(ClubIdentity("Arena FC", "ARN"), seed = 303L)
        val initialCap = save.stadium.seatingCapacity
        val res = CareerRepository.upgradeStadiumSection(save, StadiumSection.NORTH_STAND)
        assertTrue(res is CareerTransactionResult.Success)
        val updated = (res as CareerTransactionResult.Success).updatedSave
        assertTrue(updated.stadium.seatingCapacity > initialCap)
        assertTrue(updated.stadium.matchIncomeBonusCoins > save.stadium.matchIncomeBonusCoins)
    }

    @Test
    fun `duplicate match reward transactions are prevented`() {
        val save = CareerRepository.createNewCareer(ClubIdentity("Reward FC", "RWD"), seed = 404L)
        val (afterFirst, reward1) = CareerRepository.processMatchCompletion(
            save = save,
            matchTransactionId = "match_tx_1",
            isCupMatch = false,
            playerGoals = 2,
            opponentGoals = 0,
            difficulty = AIDifficulty.AMATEUR
        )
        assertTrue(reward1.totalCoinsAwarded > 0)

        val (afterDup, reward2) = CareerRepository.processMatchCompletion(
            save = afterFirst,
            matchTransactionId = "match_tx_1",
            isCupMatch = false,
            playerGoals = 2,
            opponentGoals = 0,
            difficulty = AIDifficulty.AMATEUR
        )
        assertEquals(0, reward2.totalCoinsAwarded)
        assertEquals(afterFirst.economy.coins, afterDup.economy.coins)
    }

    @Test
    fun `save manager persists atomically and recovers corrupted primary from backup`() {
        val tempDir = createTempDirectory("apex_save_test").toFile()
        try {
            val sm = SaveManager(tempDir)
            var save = CareerRepository.createNewCareer(ClubIdentity("Save FC", "SAV"), seed = 505L)
            assertTrue(sm.saveCareer(save))

            // Second save creates .bak backup of first, then updates primary
            save = CareerRepository.setFormation(save, Formation.F_4_4_2)
            assertTrue(sm.saveCareer(save))

            // Corrupt primary file intentionally
            File(tempDir, "career_save.json").writeText("{corrupted_json!!!", Charsets.UTF_8)

            val loaded = sm.loadCareer()
            assertTrue(loaded is SaveLoadResult.Success)
            val success = loaded as SaveLoadResult.Success
            assertTrue("Should recover from .bak backup", success.recoveredFromBackup)
            assertEquals("Save FC", success.save.playerClub.identity.clubName)

            // Verify v1 -> v2 migration
            val v1Json = File(tempDir, "career_save.json").readText().replace("\"schemaVersion\":2", "\"schemaVersion\":1")
            val migrated = sm.parseAndMigrateCareer(v1Json)
            assertNotEquals(null, migrated)
            assertEquals(2, migrated?.schemaVersion)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
