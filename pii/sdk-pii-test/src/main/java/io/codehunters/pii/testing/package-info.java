/**
 * Test-time checks that no document value leaks out of a service: {@link
 * io.codehunters.pii.testing.PiiAssertions} for {@code toString()}, {@link
 * io.codehunters.pii.testing.PiiCompleteness} so no value-holding type goes without a {@link
 * io.codehunters.pii.testing.PiiCase}, and {@link io.codehunters.pii.testing.LogCapture}, {@link
 * io.codehunters.pii.testing.SpanCapture} and {@link io.codehunters.pii.testing.OutboxLeakScan} for
 * the outbound channels. Failure messages name an index, a class or a column, never the leaked
 * text, so a failing check cannot itself leak the value into build logs.
 */
package io.codehunters.pii.testing;
