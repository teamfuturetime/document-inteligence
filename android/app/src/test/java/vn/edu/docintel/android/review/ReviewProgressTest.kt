package vn.edu.docintel.android.review

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class ReviewProgressTest {
    private val ids = listOf("deleted", "empty", "zero", "restored", "omitted")
    private val missing = DocumentValue.Missing
    private val restored = ReviewDecision(false, missing)
    private val snapshot = ReviewSnapshot(
        target = ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don"),
        revision = 1,
        status = "draft",
        definitions = ids.map { ReviewDefinition(it, it, "text", true) },
        machine = ids.associateWith { DocumentValue.Text("prediction") },
        decisions = mapOf(
            "deleted" to ReviewDecision(true, missing),
            "empty" to ReviewDecision(true, DocumentValue.Text("")),
            "zero" to ReviewDecision(true, DocumentValue.Integer(0)),
            "restored" to restored,
        ),
        effective = emptyMap(),
        validation = emptyList(),
    )

    @Test fun countsDecisionsRegardlessOfValueAndIgnoresMachinePredictions() {
        val progress = ReviewUiState().progressFor(snapshot)
        assertEquals(5, progress.total)
        assertEquals(3, progress.reviewed)
        assertEquals(0, progress.fieldsWithErrors)
        assertEquals(listOf(true, true, true, false, false), progress.fields.map { it.reviewed })
    }

    @Test fun localRestorationOverridesPersistedReviewAndLocalReviewOverridesOmission() {
        val state = ReviewUiState(draft = mapOf(
            "deleted" to restored,
            "omitted" to ReviewDecision(true, missing),
        ))
        assertEquals(listOf(false, true, true, false, true), state.progressFor(snapshot).fields.map { it.reviewed })
        val saved = snapshot.copy(decisions = snapshot.decisions + state.draft)
        assertEquals(state.progressFor(snapshot).fields, ReviewUiState().progressFor(saved).fields)
    }

    @Test fun countsEachErroredFieldOnceEvenWhenThatFieldIsReviewed() {
        val invalid = snapshot.copy(validation = listOf(
            ReviewValidation("zero", "range", "range"),
            ReviewValidation("zero", "consistency", "consistency"),
            ReviewValidation("omitted", "required", "required"),
        ))
        val progress = ReviewUiState().progressFor(invalid)
        assertEquals(2, progress.fieldsWithErrors)
        assertEquals(3, progress.reviewed)
        assertEquals(listOf(false, false, true, false, true), progress.fields.map { it.hasError })
    }

    @Test fun movesToTheNextAttentionFieldAndWrapsWithoutSelectingTheCurrentField() {
        val progress = ReviewProgress(listOf(
            ReviewFieldProgress("reviewed", "Reviewed", true, false),
            ReviewFieldProgress("invalid", "Invalid", true, true),
            ReviewFieldProgress("unchecked", "Unchecked", false, false),
        ))
        assertEquals("invalid", progress.nextToCheck()?.id)
        assertEquals("unchecked", progress.nextToCheck("invalid")?.id)
        assertEquals("invalid", progress.nextToCheck("unchecked")?.id)
        assertEquals(null, ReviewProgress(progress.fields.take(1)).nextToCheck())
        assertEquals(null, ReviewProgress(listOf(progress.fields[1])).nextToCheck("invalid"))
    }

    @Test fun previousAndNextNeverWrapAtTheBoundary() {
        val progress = ReviewUiState().progressFor(snapshot)
        assertEquals(null, progress.neighbor(0, -1))
        assertEquals("empty", progress.neighbor(0, 1)?.id)
        assertEquals("restored", progress.neighbor(4, -1)?.id)
        assertEquals(null, progress.neighbor(4, 1))
    }

    @Test fun anEmptySchemaHasNoActionableDestinationOrErrors() {
        val progress = ReviewUiState().progressFor(snapshot.copy(definitions = emptyList()))
        assertEquals(0, progress.total)
        assertEquals(0, progress.reviewed)
        assertEquals(0, progress.fieldsWithErrors)
        assertEquals(null, progress.nextToCheck())
        assertEquals(null, progress.neighbor(0, 1))
    }

    @Test fun checksDoNotMoveAnAlreadyReviewedFieldUnlessItHasAFieldError() {
        val reviewed = snapshot.definitions.associate { it.id to ReviewDecision(true, DocumentValue.Missing) }
        val persisted = snapshot.copy(decisions = reviewed)
        assertEquals(null, ReviewUiState().progressFor(persisted).nextToCheck())
        val problem = ReviewValidation("zero", "invalid", "invalid")
        val invalid = ReviewUiState().progressFor(persisted.copy(validation = listOf(problem)))
        assertEquals(persisted.definitions.size, invalid.reviewed)
        assertEquals("zero", invalid.nextToCheck()?.id)
        assertEquals(null, invalid.nextToCheck("zero"))
    }

    @Test fun validationForAnUnknownFieldDoesNotInventAReviewDestination() {
        val invalid = snapshot.copy(validation = listOf(ReviewValidation("not-a-field", "invalid", "invalid")))
        val progress = ReviewUiState().progressFor(invalid)
        assertEquals(ids, progress.fields.map { it.id })
        assertEquals(0, progress.fieldsWithErrors)
        assertEquals("restored", progress.nextToCheck()?.id)
    }

    @Test fun navigationOrderComesFromTheSchemaRatherThanTheDecisionMaps() {
        val reversed = snapshot.copy(definitions = snapshot.definitions.reversed())
        val draft = mapOf("deleted" to restored, "zero" to restored)
        val progress = ReviewUiState(draft = draft).progressFor(reversed)
        assertEquals(ids.reversed(), progress.fields.map { it.id })
        assertEquals("omitted", progress.nextToCheck()?.id)
        assertEquals("restored", progress.neighbor(0, 1)?.id)
        assertEquals("zero", progress.nextToCheck("restored")?.id)
    }
}
