# Textile Management Swing

JavaFX desktop client for the textile management application.

The desktop client depends on `com.aarudh:textile-management-commons:0.5.0`. With JDK 21, run `mvn clean install` in the matching commons checkout and start the matching backend first. For a published release, configure Maven credentials in `~/.m2/settings.xml` using server id `github` and a GitHub personal access token (classic) with `read:packages`. Keep the token out of source control.

```bash
mvn javafx:run
```

The client connects to `http://localhost:8080/api/v1` by default. Set `EXPORT_MANAGEMENT_API_URL` or the `export-management.api-url` Java system property to use another backend URL. Use HTTPS when connecting to another machine.

## Sign in and manage access

On first startup, the backend creates an administrator from `AARUDH_ADMIN_USERNAME` and `AARUDH_ADMIN_PASSWORD`. Set these on the backend only. Sign in with that account to open **Users & roles** on PO Tracking.

1. **Roles > New role**: name the role and select **Create customer**, **Edit customer**, both or neither. For example, give Sales permission to create customers without changing existing records. Use **Edit role** to change its permissions later.
2. **Users > New user**: enter a username, confirm the password (at least 12 characters, at most 72 UTF-8 bytes) and select one or more roles. Permissions from the selected roles are combined.
3. **Users > Edit user**: change roles, uncheck **Enabled** to disable an account, or enter a new password. Leave both password fields empty to keep the existing password. You cannot edit your own account. Set up a second trusted administrator for password resets.

The built-in roles cannot be edited. **ADMIN** has all permissions, including exclusive access to **Configuration** and **Users & roles**. **STAFF** can work with POs, checklists, production and uploads, and view/select customers. Adding STAFF does not cancel permissions from other roles.

Use **Sign out** on PO Tracking before handing over a shared computer. Reminders run only while signed in. When your account or effective permissions change, sign in again.

Use **Customers** to view customers. Add and Edit are enabled separately by permission. New POs must be linked to a customer; users with Create customer can also add one directly from the New PO or Edit PO form. A customer needs a name and at least one of email or phone. Addresses and GST number can be added or edited later.

## Configure document alerts

1. Open **Configuration** on PO Tracking. Choose Domestic or Export and a template, then **Load saved template** to edit its saved revision. Unsaved changes are discarded after confirmation. **Copy current draft** creates a separate named template from your current edits. Changes do not take effect until **Save revision**. The Standard templates have no timers until you configure them.
2. Select **Manage departments** to add the shared department options used by process owners, document owners and approving departments. The list is global across order types and templates. Existing saved workflow values are retained if you remove a choice.
3. In **Processes**, add processes and choose prerequisites (all or any). Independent processes can run together. Expected hours are for planning only. Start processes manually; automatic completion requires a started process and satisfied blocking documents.
4. In **Documents**, add or edit a rule. Choose required/optional, approval, departments and file types. Built-in documents retain PDF support. Custom documents do not need a software release.
5. In **Deadline triggers**, choose the event that starts the clock: PO creation, delivery, a process starting/completing, or another document being uploaded/approved. Process/document triggers require a source. In **Time to submit**, enter an offset and units: event-based triggers count forward; delivery-based triggers count backward. A blank offset means **no primary due date and no yellow/red deadline alert**. An optional delivery safety deadline can still apply; the earlier due date wins. The cutoff is used for day-based deadlines.
6. In **Alerts**, set when an approaching deadline turns yellow/red. Example: a 4-hour deadline after manufacturing completes at 10:00, with yellow 120 and red 30 minutes, turns yellow at 12:00, red at 13:30, and overdue at 14:00. Priority orders equally urgent tasks.
7. **Notifications** controls desktop pop-ups, sound, flashing, working hours, time zone, weekends, holidays and repeats. Use `HH:mm` times and an IANA zone such as `Asia/Kolkata`. Keep the desktop client running; it polls every 30 seconds. Dismissing a reminder does not complete work.
8. **Preview sample deadlines** shows what a new PO's checklist would look like using the sample creation and delivery dates you enter. Delivery date is needed to calculate delivery-based or safety deadlines; preview does not save or change a PO.
9. **Save revision** defaults to **New POs only**, leaving current orders unchanged. Choose **Selected active POs** to enable the list and select open POs of the chosen order type, or **All active POs of this type**. Closed/cancelled POs are excluded. Applying a revision changes those POs' workflow snapshots, so review the confirmation before proceeding.

Choose a template when creating a PO. Click the info button under **Document alerts**, or open **Production Status > Checklist & processes**. Uploading sets Received or Awaiting approval. Replacing an upload preserves previous versions and resets approval. Marking an item Not required needs a reason. The **Processes** tab records actual start and completion times. Linked production logs also accept `STARTED` and `COMPLETED`; other free text does not trigger transitions. Use **Refresh** in an open checklist after another user changes the PO.
