"""Writes docs/TEST_REPORT.md from the JUnit XML results of :app:testDebugUnitTest."""
import glob, re, sys, datetime, xml.etree.ElementTree as ET
SECTIONS = [
    ("MoneyTest", "Money parsing, precision and CSV safety"),
    ("AmountCalculatorTest", "Calculator keypad arithmetic"),
    ("RecurrenceTest", "Scheduled transaction recurrence"),
    ("BudgetPeriodTest", "Budget periods and states"),
    ("GoalAndProjectMathTest", "Goal progress and project summary math"),
    ("RepositoryTest", "Accounts, transactions, sorting, transfers, budgets, goals, projects and schedules against a real Room database"),
    ("BackupEngineTest", "Backup creation, restore, validation and rollback"),
    ("MigrationTest", "Schema validation, foreign keys and starter-database import"),
    ("PaymasterImportTest", "Paymaster 9.5 backup import"),
    ("CriticalJourneysTest", "UI journeys through the real app (Hilt, Compose, Room)"),
    ("OnboardingTest", "First launch onboarding"),
    ("ArabicRtlTest", "Arabic and right-to-left layout"),
    ("ScreenshotsLightEn", "Screenshot run, light theme, English"),
    ("ScreenshotsDarkEn", "Screenshot run, dark theme, English"),
    ("ScreenshotsLightAr", "Screenshot run, light theme, Arabic (RTL)"),
]
def words(name):
    name = re.sub(r"([a-z0-9])([A-Z])", r"\1 \2", name).replace("_", " ")
    return name[0].lower() + name[1:]
cases = {}
for f in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    root = ET.parse(f).getroot()
    for tc in root.iter("testcase"):
        cls = tc.get("classname").split(".")[-1]
        st = "fail" if tc.find("failure") is not None or tc.find("error") is not None else ("skipped" if tc.find("skipped") is not None else "pass")
        cases.setdefault(cls, []).append((tc.get("name"), st))
total = sum(len(v) for v in cases.values()); passed = sum(1 for v in cases.values() for _, s in v if s == "pass")
failed = sum(1 for v in cases.values() for _, s in v if s == "fail"); skipped = total - passed - failed
out = [sys.stdin.read().replace("{TOTAL}", str(total)).replace("{PASSED}", str(passed)).replace("{FAILED}", str(failed)).replace("{SKIPPED}", str(skipped))]
for cls, title in SECTIONS:
    if cls not in cases: continue
    out.append(f"## {title}\n\n`{cls}`\n\n| Test | Result |\n|---|---|")
    out += [f"| {words(n)} | {s} |" for n, s in cases[cls]]
    out.append("")
rest = [c for c in cases if c not in dict(SECTIONS)]
if rest: print("unlisted classes:", rest, file=sys.stderr)
print("\n".join(out))
