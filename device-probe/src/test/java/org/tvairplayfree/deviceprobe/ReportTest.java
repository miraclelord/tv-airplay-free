// SPDX-License-Identifier: GPL-3.0-only
package org.tvairplayfree.deviceprobe;

import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.*;

public class ReportTest {
    @Test public void escapesUntrustedDeviceStringsAndControls() {
        assertEquals("\"电视\\n\\r\\t\\\"\\\\\\u0000\"", Report.encode("电视\n\r\t\"\\\u0000"));
        assertEquals("\"\\ud83d\\ude00\"", Report.encode("\ud83d\ude00"));
    }
    @Test public void declarationsNeverImplyAirPlayOrVisualSuccess() {
        Report report = new Report();
        Map<String, Object> result = Report.map();
        result.put("automaticStatus", Report.PASS);
        result.put("visualObservation", Report.UNKNOWN);
        result.put("decoder", "vendor\"name\nline");
        int index = report.addTest(result);
        result.put("automaticStatus", Report.FAIL);
        assertTrue(report.json().startsWith("{\"schemaVersion\":1,"));
        assertTrue(report.json().contains("\"airPlayStatus\":\"NOT_RUN\""));
        assertTrue(report.json().contains("\"automaticStatus\":\"PASS\""));
        assertTrue(report.json().contains("\"visualObservation\":\"UNKNOWN\""));
        report.observe(index, Report.FAIL);
        assertTrue(report.json().contains("\"visualObservation\":\"FAIL\""));
        assertTrue(report.text().contains("不代表 AirPlay"));
    }
    @Test public void exceptionsAreRecordedWithLocation() {
        Report report = new Report();
        report.error("codec", new IllegalStateException("vendor failure"));
        assertTrue(report.json().contains("java.lang.IllegalStateException: vendor failure"));
        assertTrue(report.json().contains("\"where\":\"codec\""));
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsInventedObservation() {
        Report report = new Report();
        report.observe(report.addTest(Report.map()), "probably works");
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsNonJsonNumbers() {
        Report.encode(Double.NaN);
    }
    @Test public void runningSampleReplacesPendingEntryAndPreservesOtherPendingTests() {
        Report report = new Report();
        Map<String, Object> result = Report.map();
        result.put("asset", "480p-baseline.mp4");
        result.put("automaticStatus", Report.FAIL);
        result.put("visualObservation", Report.UNKNOWN);
        assertEquals(0, report.addTest(result));
        assertTrue(report.json().contains("\"asset\":\"720p-main.mp4\",\"automaticStatus\":\"NOT_RUN\""));
        assertEquals(1, report.json().split("480p-baseline", -1).length - 1);
    }
}
