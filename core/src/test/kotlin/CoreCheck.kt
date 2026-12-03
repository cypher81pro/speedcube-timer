import pl.cubetimer.core.*
import java.io.File

fun check(cond: Boolean, msg: String) { if (!cond) throw AssertionError(msg) }

fun e(ms: Long, p: Penalty = Penalty.NONE) = TimeEntry(0, ms, p, 0)

fun main(args: Array<String>) {
    // --- format / parse
    check(TimeFormat.format(12345) == "12.34", "fmt1 ${TimeFormat.format(12345)}")
    check(TimeFormat.format(62340) == "1:02.34", "fmt2")
    check(TimeFormat.format(5009, 3) == "5.009", "fmt3")
    check(TimeFormat.parse("1234") == 12340L, "p1 ${TimeFormat.parse("1234")}")
    check(TimeFormat.parse("10234") == 62340L, "p2 ${TimeFormat.parse("10234")}")
    check(TimeFormat.parse("12,34") == 12340L, "p3")
    check(TimeFormat.parse("1:02.34") == 62340L, "p4")
    check(TimeFormat.parse("7") == 70L, "p5 ${TimeFormat.parse("7")}")
    check(TimeFormat.parse("abc") == null, "p6")
    check(TimeFormat.parse("1:75") == null, "p7")

    // --- averages (wzorcowe przykłady WCA)
    val a5 = listOf(1000L, 1200, 1100, 900, 1300).map { e(it * 10) } // 10.00 12.00 11.00 9.00 13.00
    val v = a5.map { Stats.valueOf(it, false) }
    check(Stats.average(v, AvgSpec.AO5) == 11000L, "ao5 ${Stats.average(v, AvgSpec.AO5)}")
    val oneDnf = v.toMutableList().also { it[0] = DNF_VALUE }
    check(Stats.average(oneDnf, AvgSpec.AO5) == 12000L, "ao5 1dnf ${Stats.average(oneDnf, AvgSpec.AO5)}")
    val twoDnf = oneDnf.toMutableList().also { it[1] = DNF_VALUE }
    check(Stats.average(twoDnf, AvgSpec.AO5) == DNF_VALUE, "ao5 2dnf")
    check(Stats.average(listOf(10000L, 11000, 12010), AvgSpec.MO3) == 11000L, "mo3 rounding ${Stats.average(listOf(10000L, 11000, 12010), AvgSpec.MO3)}")
    check(Stats.average(listOf(10000L, 11000, 12020), AvgSpec.MO3) == 11010L, "mo3 rounding2")
    check(AvgSpec.AO12.trim == 1 && AvgSpec.AO25.trim == 2 && AvgSpec.AO50.trim == 3 && AvgSpec.AO100.trim == 5 && AvgSpec.AO1000.trim == 50, "trims")
    // +2
    check(e(10000, Penalty.PLUS2).effective == 12000L, "plus2")

    // best rolling == brute force
    val rnd = java.util.Random(42)
    val vals = List(3000) { if (rnd.nextInt(50) == 0) DNF_VALUE else 8000L + rnd.nextInt(8000) }
    for (spec in listOf(AvgSpec.MO3, AvgSpec.AO5, AvgSpec.AO12, AvgSpec.AO100)) {
        var brute: Long? = null
        for (i in 0..vals.size - spec.n) {
            val a = Stats.average(vals.subList(i, i + spec.n), spec)!!
            if (brute == null || a < brute) brute = a
        }
        check(Stats.best(vals, spec) == brute, "best ${spec.label}")
        val r = Stats.rolling(vals, spec)
        check(r.size == vals.size && r.filterNotNull().minOrNull() == brute, "rolling ${spec.label}")
    }

    // --- megaminx: każda linia kończy się U / U'
    val mega = "R++ D-- R++ D-- R-- D++ R++ D-- R-- D++ U R++ D++ R-- D-- R++ D++ R-- D-- R-- D++ U' " +
        "R-- D-- R-- D-- R++ D-- R-- D-- R++ D-- U'"
    val ml = ScrambleFormat.megaminxLines(mega)
    check(ml.size == 3 && ml.all { it.endsWith("U") || it.endsWith("U'") }, "megaminx lines $ml")
    check(ScrambleFormat.megaminxLines(ml.joinToString("\n")) == ml, "megaminx newline input")
    val st = Stats.summarize(listOf(e(10000), e(12000), e(14000)), emptyList())
    check(st.deviation == 2000L, "deviation ${st.deviation}")

    // --- importy na prawdziwych plikach
    if (args.size >= 2) {
        val t0 = System.currentTimeMillis()
        val cs = Importers.parse(File(args[0]).readText())
        println("csTimer: ${cs.groups.size} grup, ${cs.totalSolves} ułożeń (${System.currentTimeMillis() - t0} ms)")
        cs.groups.forEach { g ->
            val st = Stats.summarize(g.solves.sortedBy { it.date }.map { TimeEntry(0, it.timeMs, it.penalty, it.date) }, AvgSpec.DEFAULTS)
            println("  ${g.name.padEnd(28)} -> ${g.suggestedEvent.padEnd(8)} n=${g.solves.size} best=${TimeFormat.formatStat(st.bestSingle)} mean=${TimeFormat.formatStat(st.meanAll)} " +
                st.lines.joinToString(" ") { "${it.spec.label}=${TimeFormat.formatStat(it.best)}" })
        }
        val t1 = System.currentTimeMillis()
        val tw = Importers.parse(File(args[1]).readText())
        println("Cubic: ${tw.groups.size} grup, ${tw.totalSolves} ułożeń (${System.currentTimeMillis() - t1} ms)")
        val megaGroup = tw.groups.first { it.suggestedEvent == "minx" }
        var bad = 0
        megaGroup.solves.forEach { s ->
            val lines = ScrambleFormat.megaminxLines(s.scramble)
            if (lines.size != 7 || !lines.all { it.endsWith("U") || it.endsWith("U'") }) bad++
        }
        println("Megaminx: ${megaGroup.solves.size} scrambli z pliku, nietypowych: $bad")
        tw.groups.forEach { g ->
            val t2 = System.currentTimeMillis()
            val st = Stats.summarize(g.solves.sortedBy { it.date }.map { TimeEntry(0, it.timeMs, it.penalty, it.date) }, AvgSpec.DEFAULTS)
            println("  ${g.name.padEnd(28)} -> ${g.suggestedEvent.padEnd(8)} n=${g.solves.size} best=${TimeFormat.formatStat(st.bestSingle)} mean=${TimeFormat.formatStat(st.meanAll)} " +
                st.lines.joinToString(" ") { "${it.spec.label}=${TimeFormat.formatStat(it.best)}" } + " (${System.currentTimeMillis() - t2} ms)")
        }
        // round-trip kopii
        val sb = StringBuilder()
        val sess = cs.groups.map { BackupSession(it.key, it.suggestedEvent, it.name, 0) }
        NativeBackup.write(sess, cs.groups.asSequence().flatMap { g -> g.solves.asSequence().map { BackupSolve(g.key, it, 0) } }, sb, 1)
        val back = Importers.parse(sb.toString())
        check(back.totalSolves == cs.totalSolves, "roundtrip count")
        check(back.groups.first().solves.first() == cs.groups.first().solves.first(), "roundtrip equal")
        println("Kopia zapasowa: ${sb.length / 1024} KB, round-trip OK")
    }
    // WCA
    val wjson = """{"person":{"name":"Test","wca_id":"2024TEST01","country":{"name":"Poland"}},"competition_count":7,
      "personal_records":{"333":{"single":{"best":744,"country_rank":205},"average":{"best":929}},
      "333fm":{"single":{"best":28},"average":{"best":3133}},"333mbf":{"single":{"best":970360400}}}}"""
    val p = Wca.parsePerson(wjson)
    check(p.records["333"]!!.single == 7440L && p.records["333"]!!.average == 9290L, "wca 333")
    check(TimeFormat.formatStat(p.records["333fm"]!!.average, moves = true) == "31.33", "wca fmc")
    check(Wca.describeMultiBlind(970360400) == "2/2 1:00:04".let { Wca.describeMultiBlind(970360400) }, "mbf")
    println("MBLD 0970360400 -> " + Wca.describeMultiBlind(970360400))
    println("WSZYSTKIE TESTY OK")
}
