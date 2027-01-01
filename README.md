# Textile Management Swing

JavaFX desktop client for the textile management application.

The desktop client depends on `com.aarudh:textile-management-commons:0.3.0`. Run `mvn clean install` in the matching commons checkout and start the matching backend first. For a published release, configure Maven credentials in `~/.m2/settings.xml` using server id `github` and a GitHub personal access token (classic) with `read:packages`. Keep the token out of source control.

```bash
mvn javafx:run
```

The client connects to `http://localhost:8080/api/v1` by default. Set `EXPORT_MANAGEMENT_API_URL` or the `export-management.api-url` Java system property to use another backend URL.

Use **Customers** from the PO tracking screen to add or edit customer details. New POs must be linked to a customer; customers can also be added directly from the PO form. A customer needs a name and at least one of email or phone. Addresses and GST number can be added or edited later.

## Configure document alerts

1. Open **Configuration** on PO Tracking. Choose Domestic or Export and a template, then **Load**. **Copy template** creates a named draft for the same order type. The Standard templates have no timers until you set them.
2. In **Processes**, add processes and choose prerequisites (all or any). Independent processes can run together. Expected hours are for planning only. Start processes manually; automatic completion requires a started process and satisfied blocking documents.
3. In **Documents**, add or edit a rule. Choose required/optional, approval, teams and file types. Built-in documents retain PDF support. Custom documents do not need a software release.
4. In **Workflow**, choose a trigger. In **Deadlines**, specify minutes/hours after an event or before delivery, or calendar/working days at the cutoff time. Blank offset disables the primary timer; zero means the trigger itself for minutes/hours. An optional safety cutoff applies even if a dependency is late. The earlier deadline wins.
5. In **Escalations**, enter yellow and red lead times in minutes. Example: manufacturing completed at 10:00, four-hour offset, yellow 120 and red 30 gives yellow at 12:00, red at 13:30 and overdue at 14:00. Priority orders equally urgent tasks. The row takes the most urgent required task. Green means all required documents satisfied; grey means closed.
6. **Notifications** controls desktop pop-ups, sound, flashing, working hours, time zone, weekends, holidays and repeats. Use `HH:mm` times and an IANA zone such as `Asia/Kolkata`. Keep the desktop client running; it polls every 30 seconds. Dismissing a reminder does not complete work.
7. Preview, then **Save changes**. New orders only is the default. Applying to selected or all active POs replaces their templates for that order type. Keep existing document keys and started processes when applying revisions. Closed POs are excluded.

Choose a template when creating a PO. Click the info button under **Document alerts**, or open **Production Status > Checklist & processes**. Uploading sets Received or Awaiting approval. Replacing an upload preserves previous versions and resets approval. Marking an item Not required needs a reason. The **Processes** tab records actual start and completion times. Linked production logs also accept `STARTED` and `COMPLETED`; other free text does not trigger transitions. Use **Refresh** in an open checklist after another user changes the PO.
