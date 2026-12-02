package com.nuvio.app.features.streams
import com.nuvio.app.features.addons.RawHttpResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.*
class SourceReadinessTest {
 private fun response(status:Int=200, type:String="", body:String="") = RawHttpResponse(status,"","https://test.invalid/media",body,mapOf("Content-Type" to type))
 @Test fun htmlErrorPageCannotGetGreenStatus() { assertEquals(SourceReadiness.FAILED,classifySourceResponse(response(type="video/mp4",body="<!doctype html><html>blocked</html>"))) }
 @Test fun forbiddenAndExpiredSourcesFail() { assertEquals(SourceReadiness.FAILED,classifySourceResponse(response(status=403))); assertEquals(SourceReadiness.FAILED,classifySourceResponse(response(status=404))) }
 @Test fun actualManifestIsRecognized() { assertEquals(SourceReadiness.REACHABLE,classifySourceResponse(response(body="#EXTM3U\n#EXTINF:6\nsegment.ts"))) }
 @Test fun successWithUnknownPayloadIsNotClaimedPlayable() { assertEquals(SourceReadiness.UNKNOWN,classifySourceResponse(response(body="OK"))) }
 @Test fun mediaTypeAcceptsPartialVideoResponse() { assertEquals(SourceReadiness.REACHABLE,classifySourceResponse(response(status=206,type="video/mp4"))) }
 @Test fun externalSitePlayerIsNotReportedAsPlayableMedia() = runTest {
  val stream=StreamItem(externalUrl="https://example.invalid/player",addonName="Test",addonId="test")
  assertEquals(SourceReadiness.EXTERNAL,SourceReadinessChecks.check(stream))
 }

 @Test fun concurrentCardsForTheSameSourceShareOneReadinessRequest() = runTest {
  val coordinator = SourceReadinessCheckCoordinator()
  val loaderStarted = CompletableDeferred<Unit>()
  val finishLoader = CompletableDeferred<Unit>()
  var calls = 0

  val checks = List(8) {
   async {
    coordinator.check("same-media-url") {
     calls += 1
     loaderStarted.complete(Unit)
     finishLoader.await()
     SourceReadiness.REACHABLE
    }
   }
  }

  loaderStarted.await()
  finishLoader.complete(Unit)

  assertEquals(List(8) { SourceReadiness.REACHABLE }, checks.awaitAll())
  assertEquals(1, calls)
 }
}
