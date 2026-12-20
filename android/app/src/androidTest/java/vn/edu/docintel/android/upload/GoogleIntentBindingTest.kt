package vn.edu.docintel.android.upload

import android.net.Uri
import java.io.IOException
import org.docintel.client.*
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.session.RecognitionProvider

/** Controlled authenticated lease codec; no real Google or HTTP. */
class GoogleIntentBindingTest {
    private fun client():SessionClient {
        val endpoint=BackendEndpoint("http://10.0.2.2:18558","http://localhost:5173",true)
        val client=SessionClient(endpoint,{_,_->ApiTransport.Response(200,mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")),
            ("""{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}""").toByteArray())},SessionJson())
        client.login("alpha","synthetic-passphrase".toCharArray(),CallCancellation());return client
    }
    private fun intent(client:SessionClient):GoogleUploadIntent {
        val consent=UploadConsent(ConsentContext(1,2,"hoa_don","sample",RecognitionProvider.GOOGLE,"controlled-model"))
        consent.rights=true;consent.send=true
        return GoogleUploadIntent(client.lease(),SelectedImage(Uri.parse("content://synthetic/current"),"image/png",null,100,"a".repeat(64)),consent)
    }
    @Test fun exactImageIdentityAndOriginalLeaseAreRequired() {
        val c=client();val i=intent(c)
        try {
            i.verify(c,i.image,i.consent.context)
            assertThrows(IllegalArgumentException::class.java){i.verify(c,i.image.copy(),i.consent.context)}
            assertThrows(IllegalArgumentException::class.java){i.verify(c,i.image,i.consent.context.copy(owner=2))}
            c.forget();assertThrows(IOException::class.java){i.verify(c,i.image,i.consent.context)}
        }finally{c.forget()}
    }
    @Test fun contextBindingAndClearRevokePendingApproval() {
        val c=client();val model=UploadViewModel()
        try {
            model.bind(1,2);val i=intent(c);model.prepareGoogle(i);model.bind(2,2)
            assertNull(model.state.pendingGoogle);assertFalse(i.consent.approve())
            val next=intent(c);model.prepareGoogle(next);model.clear()
            assertNull(model.state.pendingGoogle);assertFalse(next.consent.approve())
        }finally{c.forget()}
    }
    @Test fun cancelRevokesPreparedIntentWithoutStartingUpload() {
        val c=client();val model=UploadViewModel();val i=intent(c)
        try {model.prepareGoogle(i);model.cancel();assertNull(model.state.pendingGoogle);assertFalse(i.consent.approve());assertEquals(UploadPhase.EMPTY,model.state.phase)}finally{c.forget()}
    }
    @Test fun duplicatePreparationPreservesOneOriginalApproval() {
        val c=client();val model=UploadViewModel();val i=intent(c)
        try {model.prepareGoogle(i);model.prepareGoogle(i);assertSame(i,model.state.pendingGoogle);assertTrue(i.consent.approve())}finally{model.clear();c.forget()}
    }
}
