# Textile Management Swing

JavaFX desktop client for the textile management application.

The desktop client depends on `com.aarudh:textile-management-commons:0.2.0`, published to GitHub Packages. Configure Maven credentials in `~/.m2/settings.xml` using server id `github` and a GitHub personal access token (classic) with `read:packages`. Keep the token out of source control, and ensure this repository has read access to the package.

```bash
mvn javafx:run
```

The client connects to `http://localhost:8080/api/v1` by default. Set `EXPORT_MANAGEMENT_API_URL` or the `export-management.api-url` Java system property to use another backend URL.

Use **Customers** from the PO tracking screen to add or edit customer details. New POs must be linked to a customer; customers can also be added directly from the PO form. A customer needs a name and at least one of email or phone. Addresses and GST number can be added or edited later.
