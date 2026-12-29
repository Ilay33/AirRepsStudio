package io.github.ilay33.airrepsstudio.race.firmware

/** Read-only installed-firmware verification, mirroring AirReps Studio's
 * firmwareVerify.ts (MIT): hash active CM4 + ROFS via RACE 0x0431 and match
 * Studio's catalog. Never writes. */
object InstalledFirmwareVerify {
    data class Entry(val project: String, val version: String, val channel: String,
                     val cm4Length: Int, val cm4Sha: String, val rofsSha: String)
    data class Result(val status: String, val detail: String, val cm4Sha: String?, val rofsSha: String?)

    /** A Studio v2.1.1 build known by package header/file SHA-256 only.
     * Upstream gave no installed CM4/ROFS partition hashes for these,
     * so they are deliberately NOT in [ENTRIES]: classify cannot verify
     * them yet and must not guess a partition hash from a header hash. */
    data class PendingEntry(val project: String, val version: String, val channel: String,
                            val headerSha: String, val fileSha: String?, val note: String)

    const val CM4_ADDR = 0x001CA000
    const val ROFS_ADDR = 0x0046F000
    const val ROFS_LENGTH = 0x00032000

    /** Recommended builds named in classify details. S865 stays on
     * v1.7.0 until Test 6 is tried on real earbuds. */
    val RECOMMENDED: Map<String, String> = mapOf(
        "S705" to "V310.1.705.59.ULTRA.v1.8.0",
        "S865" to "V310.1.865.10.ULTRA.v1.7.0",
    )

    val ENTRIES = listOf(
        Entry("S705", "V310.1.705.59.ULTRA.v1.7.0", "older", 0x00195000,
            "1790124e0f7a525acaef616b731d8b06d785f1ecfe1e5bea02f8592f60d9916f",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        // Finished v1.8.0 is the same code as Test 5 (same CM4/ROFS,
        // verified on real earbuds reporting v1.8.0), so it is listed
        // first and classify names the finished build unless the
        // earbuds themselves report the Test 5 version string.
        Entry("S705", "V310.1.705.59.ULTRA.v1.8.0", "latest", 0x00195000,
            "c9801508ddc48f5cdd655a791b33f0e35ae946cf6db4baad76c23c18e27d4b22",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        // Studio v2.4.1-v2.4.5: finished v1.9.0 is the same code as
        // Test 1 (same CM4/ROFS), so it is listed first and classify
        // names the finished build. Test 12 / superseded Test 11 too.
        Entry("S705", "V310.1.705.59.ULTRA.v1.9.0", "tester-build", 0x00195000,
            "5c08ce347a9c441f68b3dd33b4c88236712227f85cfd6ff09d1bee4b6e889e0a",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.8T12", "tester-build", 0x00195000,
            "7de9e89ae06326012dcf8e955aa88c685e8933011401393cb8a4a320972bfa24",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.8T11", "tester-build", 0x00195000,
            "bd42fcf486f3b589b8fad1bb27a7ff37a894000d53e869d312f31e2691a99aa3",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        // Studio v2.3.0: upstream gave CM4/ROFS hashes for v1.9T1
        // (ROFS is the v1.7.0 one), so it classifies for real.
        Entry("S705", "V310.1.705.59.ULTRA.v1.9T1", "tester-build", 0x00195000,
            "5c08ce347a9c441f68b3dd33b4c88236712227f85cfd6ff09d1bee4b6e889e0a",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.7T1", "tester-build", 0x00195000,
            "05f242de1fc81ac692bca42954215d9f19513ecbd53e08ff7f73fd00e9fa0309",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.8T6", "tester-build", 0x00195000,
            "5981760ea00edb495c9aa4203723686105ad204424ba746a41f166cfa0dd5633",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.8T5", "tester-build", 0x00195000,
            "c9801508ddc48f5cdd655a791b33f0e35ae946cf6db4baad76c23c18e27d4b22",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.8T4", "tester-build", 0x00195000,
            "e50ca092c0fcb7be764f54a937b3bbaac15f8c759dbf7bd42c4f82ac5b033aa1",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.8T2", "tester-build", 0x00195000,
            "9d0ee333abd05d52a96d5f674174f1e0725d8df34ab9be0762f36efcf7764f5a",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S705", "V310.1.705.59.ULTRA.v1.5.0", "older", 0x00195000,
            "9ee2c4efb55f0269c81ef31e15faa5b3a2e019127e40b119e9122167ab5e98da",
            "82edc4e29cdc5e13b5419d78c64dd20b17e2e1d3b62404ca112987db7ab5395e"),
        Entry("S705", "V310.1.705.59.CC (Official Stock)", "stock", 0x00195000,
            "540a8375b143df90c20f73570c557b97065af79c15a837b00eda770687cd1afe",
            "2f7b8123263d8531f03c0a3aacbcbbdd48a3230a76eca56a428954ee5777dde1"),
        Entry("S865", "V310.1.865.10.ULTRA.v1.7.0", "latest", 0x0019D000,
            "6268a8a6feef894b65d07bf1fe287d20956281b11dcb17fe55d647a66e9a632c",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S865", "V310.1.865.10.ULTRA.v1.8T1", "tester-build", 0x0019D000,
            "4b7435ad9a4f23ed6ad99558abab7e7c760a27cf7e719d5c36b683ca68f9c497",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S865", "V310.1.865.10.ULTRA.v1.8T7", "tester-build", 0x0019D000,
            "cd584350300d896b25dd9f1d00d95c5a506025bde89969ab8d55f4e0b665b626",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S865", "V310.1.865.10.ULTRA.v1.8T6", "tester-build", 0x0019D000,
            "3b297d965569c9bb6493f8a1c15c6b7c1ee713a68666dba9ee018ed8b55b99cf",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S865", "V310.1.865.10.ULTRA.v1.8T5", "tester-build", 0x0019D000,
            "407f650b54a3a9e4c4b2750825945fb185386784322857bde21e1ed67086f9ed",
            "b35fefee1f0e331f6d7f15c7e66da4100707d0816d1f22da52c1f0067d41dd7a"),
        Entry("S865", "V310.1.865.10.ULTRA.v1.5.0", "older", 0x0019D000,
            "3b9599afaa52ee55b763e5a5cda70655aa6c5ebd516bb3c7a18e71ad71ac93f6",
            "82edc4e29cdc5e13b5419d78c64dd20b17e2e1d3b62404ca112987db7ab5395e"),
        Entry("S865", "V310.1.865.10 (Official Stock)", "stock", 0x0019D000,
            "cc95be57057c00970c665756c29eb94c9d071a2f4734bdf1f289ededecb10f20",
            "2f7b8123263d8531f03c0a3aacbcbbdd48a3230a76eca56a428954ee5777dde1"),
    )

    /** Studio v2.1.1 pending entries: S705 Test 8 /
     * Test 10 / withdrawn Test 9, S865 withdrawn Test 9, and the S52
     * guide-only iOS 27 TEST1 left/right files. */
    val PENDING_STUDIO_2_1_1 = listOf(
        PendingEntry("S705", "V310.1.705.59.ULTRA.v1.8T8", "tester-build",
            "488f2477f6175d64d696dbf45250aebd38273e355631f2f0ea3b90c5717801a7",
            null, "Nod correction; works on a first real pair, forgotten in the case."),
        PendingEntry("S705", "V310.1.705.59.ULTRA.v1.8T10", "tester-build",
            "a41cd777bedb5b02f9ec87e61f17059ef660dd558c63026fbf07f0ab6dce76fb",
            null, "Diagnostic only, install only if asked."),
        PendingEntry("S705", "V310.1.705.59.ULTRA.v1.8T9", "withdrawn",
            "d6802052b1fbfefd492444166ed8fceba6b4c097977a7e3febcd76ab4d76f42d",
            null, "Test 9 RC1 withdrawn, superseded and not listed."),
        PendingEntry("S865", "V310.1.865.10.ULTRA.v1.8T9", "withdrawn",
            "c9c81640920de6ed2da1bb0709f1939fd4fd1a88710dc249dd27f5c5911f477c",
            null, "Test 9 RC1 withdrawn, superseded and not listed."),
        PendingEntry("S52", "V130.6.52.128_ios27_TEST1_L", "guide-only",
            "ef100cf8419495fc199467a852fd1449aea9eaf075bc187faffd35603fc88590",
            null, "AB1562F guide-only left file; not normally installable."),
        PendingEntry("S52", "V130.6.52.128_ios27_TEST1_R", "guide-only",
            "92e32e27f399bf7c3c28a9e87f0f595c0e7762d72b90764628953ea96eee836f",
            null, "AB1562F guide-only right file; not normally installable."),
    )

    /** ENTRIES grouped once, order kept, instead of filtering per call.
     * The recommended build classify reports comes from [RECOMMENDED]. */
    private val entriesByProject: Map<String, List<Entry>> = ENTRIES.groupBy { it.project }

    fun classify(project: String?, cm4Sha: String?, rofsSha: String?, reportedVersion: String? = null): Result {
        val entries: List<Entry> = if (project == null) emptyList()
            else entriesByProject[project] ?: emptyList()
        if (entries.isEmpty()) return Result("unsupported",
            "No catalog entries for project ${project ?: "unknown"} (S705/S865 only).", cm4Sha, rofsSha)
        if (cm4Sha == null || rofsSha == null) return Result("unsupported",
            "Earbuds did not return a valid partition SHA-256 over RACE 0x0431.", cm4Sha, rofsSha)
        val matches = entries.filter { it.cm4Sha == cm4Sha && it.rofsSha == rofsSha }
        // Same code can ship as a test build and the finished build
        // (v1.8.0 = Test 5, v1.9.0 = Test 1): the version string the
        // earbuds report decides which name is verified.
        val match = matches.firstOrNull { it.version == reportedVersion } ?: matches.firstOrNull()
        val recommended = RECOMMENDED[project] ?: entries.first().version
        if (match != null) return Result(match.channel, when (match.channel) {
            "latest" -> "Verified latest recommended firmware (${match.version})."
            "tester-build" -> "Verified tester build (${match.version}). Latest recommended: $recommended."
            "stock" -> "Verified stock firmware (${match.version}). Update available: $recommended."
            else -> "Verified older firmware (${match.version}). Latest recommended: $recommended."
        }, cm4Sha, rofsSha)
        val cm4Only = entries.firstOrNull { it.cm4Sha == cm4Sha }
        return Result("unrecognized", if (cm4Only != null)
            "CM4 matches ${cm4Only.version}, but ROFS chimes SHA-256 is unrecognized."
            else "Active flash SHA-256 did not match any cataloged $project build.", cm4Sha, rofsSha)
    }
}
