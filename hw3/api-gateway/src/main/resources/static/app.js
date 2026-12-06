"use strict";

const form = document.getElementById("reports-form");
const assignmentInput = document.getElementById("assignment-id");
const button = form.querySelector("button");
const error = document.getElementById("error");
const summary = document.getElementById("summary");
const results = document.getElementById("results");
const rows = document.getElementById("report-rows");

const checkNames = {
    ARCHIVE_FORMAT: "Archive format",
    JAVA_SOURCES: "Java sources",
    BUILD_SYSTEM: "Build system",
    MAVEN_CONFIG: "Maven configuration",
    PROJECT_STRUCTURE: "Project structure"
};

function statusLabel(status) {
    const label = document.createElement("strong");
    label.textContent = status;
    if (status === "PASSED") label.className = "passed";
    if (status === "FAILED") label.className = "failed";
    return label;
}

function renderReports(reports) {
    let passed = 0;
    let failed = 0;
    let notAnalyzed = 0;
    const entries = document.createDocumentFragment();

    for (const {submission, report} of reports) {
        if (report === null) notAnalyzed++;
        else if (report.status === "PASSED") passed++;
        else if (report.status === "FAILED") failed++;

        const row = document.createElement("tr");
        row.insertCell().textContent = submission.studentId;
        row.insertCell().textContent = new Date(submission.submittedAt).toLocaleString("en");
        row.insertCell().textContent = submission.artifact.originalFilename;
        row.insertCell().append(statusLabel(report === null ? "Not analyzed" : report.status));
        const checksCell = row.insertCell();

        if (report === null) {
            checksCell.textContent = "—";
        } else {
            const checks = document.createElement("ul");
            for (const check of report.results) {
                const item = document.createElement("li");
                const name = Object.hasOwn(checkNames, check.code) ? checkNames[check.code] : check.code;
                const requirement = check.required ? "required" : "optional";
                item.append(name + " · ", statusLabel(check.status), " · " + requirement + " — " + check.message);
                checks.append(item);
            }
            checksCell.append(checks);
        }
        entries.append(row);
    }

    rows.replaceChildren(entries);
    results.hidden = reports.length === 0;
    summary.textContent = reports.length === 0
        ? "No submissions for this assignment."
        : `Submissions: ${reports.length} · Passed: ${passed} · Failed: ${failed} · Not analyzed: ${notAnalyzed}`;
}

form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (button.disabled) return;

    const assignmentId = encodeURIComponent(assignmentInput.value);
    button.disabled = true;
    assignmentInput.disabled = true;
    error.hidden = true;
    results.hidden = true;
    rows.replaceChildren();
    summary.textContent = "Loading reports…";
    try {
        const response = await fetch(`/assignments/${assignmentId}/reports`);
        if (!response.ok) {
            throw new Error(`Could not load reports (HTTP ${response.status}).`);
        }
        renderReports(await response.json());
    } catch (failure) {
        summary.textContent = "";
        error.textContent = failure instanceof TypeError ? "Could not reach VyshBuild. Try again." : failure.message;
        error.hidden = false;
    } finally {
        assignmentInput.disabled = false;
        button.disabled = false;
    }
});
