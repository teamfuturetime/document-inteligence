package vn.edu.docintel.android

import org.docintel.client.BackendEndpointTest
import org.docintel.client.HttpUrlConnectionTransportTest
import org.docintel.client.SessionClientRaceTest
import org.docintel.client.SessionClientTest
import org.docintel.client.SessionCookiesTest
import org.docintel.client.SessionScopeTest
import org.docintel.client.SessionLeaseTest
import org.junit.Test

/** Keep the executable host regression suite visible to Gradle and Android CI. */
class SessionCoreTest {
    @Test fun endpointPolicy() = BackendEndpointTest.main(emptyArray())
    @Test fun sessionGenerations() = SessionScopeTest.main(emptyArray())
    @Test fun privateCookieJar() = SessionCookiesTest.main(emptyArray())
    @Test fun boundedTransport() = HttpUrlConnectionTransportTest.main(emptyArray())
    @Test fun sessionHandshake() = SessionClientTest.main(emptyArray())
    @Test fun staleAccountResponses() = SessionClientRaceTest.main(emptyArray())
    @Test fun ownerBoundProductAuthorization() = SessionLeaseTest.main(emptyArray())
}
