# Textile Management Swing

JavaFX desktop client for the textile management application.

The desktop client depends on `com.aarudh:textile-management-commons:0.6.0`. With JDK 21, run `mvn clean install` in the matching commons checkout and start the matching backend first. For a published release, configure Maven credentials in `~/.m2/settings.xml` using server id `github` and a GitHub personal access token (classic) with `read:packages`. Keep the token out of source control.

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

1. Open **Configuration** on PO Tracking. Choose Domestic or Export and a template, then **Load saved template** to edit its saved revision. Unsaved changes are discarded after confirmation. **Copy current draft** creates a separate named template from your current edits. Changes take effect only after **Save revision**.
2. Select **Manage departments** to add the shared department options used by process owners, document owners and approvers.
3. In **Processes**, set each process's maximum duration in hours (`48` = 2 days; `0` means no duration alarm). Its clock starts when the process is marked **Started**. If it is not completed by its maximum, it becomes overdue. Dependencies prevent a process from starting until its prerequisites are complete. A process completed early hands off at its actual completion time, so the dependent schedule moves earlier; a late completion moves it later. The configured process durations make up the roughly 60-day estimated overall plan.
4. In **Documents**, add or edit a rule. Choose the process the document is required for, whether approval is needed, its department and allowed file types. A required document blocks that process from starting or completing until it is received/approved.
5. In **Document deadlines**, choose **By previous process completion** or **After previous process completion**. For the first process, the reference is PO creation. “By” uses the previous process's maximum completion time, but moves earlier if it actually completes early. “After” starts from its actual completion and adds the configured hours/days. Leave **No deadline** only when a deadline should not be tracked. Yellow/red warnings and overdue status apply to required documents.
6. **Alerts** sets document warning lead times and reminders. **Notifications** controls pop-ups, sound, flashing, working hours, time zone, weekends, holidays and repeats. Keep the desktop client running; it polls every 30 seconds.
7. **Preview estimated schedule** projects processes and document deadlines from the current time without creating or changing a PO. It assumes each process starts promptly after its prerequisites and finishes within its maximum, and that required documents arrive on time. It does not need a delivery date.
8. **Save revision** defaults to **New POs only**, leaving current orders unchanged. Choose **Selected active POs** to enable the list and select open POs of the chosen order type, or **All active POs of this type**. Closed/cancelled POs are excluded. Review the confirmation before applying the revision to existing POs.

Choose a template when creating a PO. Click the info button under **Document alerts**, or open **Production Status > Checklist & processes**. Uploading sets Received or Awaiting approval. Replacing an upload preserves previous versions and resets approval. Marking an item Not required needs a reason. The **Processes** tab records actual start and completion times. Linked production logs also accept `STARTED` and `COMPLETED`; other free text does not trigger transitions. Use **Refresh** in an open checklist after another user changes the PO.
