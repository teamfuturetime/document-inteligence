package vn.edu.docintel.android.upload

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.RecognitionProvider

class UploadConsentTest {
    private fun context() = ConsentContext(1,2,"hoa_don","sample",RecognitionProvider.GOOGLE,"backend-model")
    @Test fun bothIndependentDecisionsAreRequired() {
        val c=UploadConsent(context()); assertFalse(c.approve())
        c.rights=true; assertFalse(c.approve()); c.send=true; assertTrue(c.approve())
        c.rights=false; assertFalse(c.approve())
    }
    @Test fun revocationCannotBeUndoneByStaleCallbacks() {
        val c=UploadConsent(context());c.rights=true;c.send=true;c.revoke()
        c.rights=true;c.send=true;assertFalse(c.approve())
    }
    @Test fun applicationLocalAndMissingModelCannotAuthorizeGoogle() {
        for(ctx in listOf(context().copy(kind="don_de_nghi"),context().copy(provider=RecognitionProvider.LOCAL),context().copy(model=null))) {
            val c=UploadConsent(ctx);c.rights=true;c.send=true;assertFalse(c.approve())
        }
    }
    @Test fun contextIdentifiesEveryConsentBoundary() {
        val c=context()
        for(other in listOf(c.copy(owner=3),c.copy(selection=3),c.copy(kind="don_de_nghi"),c.copy(origin="synthetic"),c.copy(provider=RecognitionProvider.LOCAL),c.copy(model="changed"))) assertNotEquals(c,other)
    }
}
