# Textile Management Swing

JavaFX desktop client for the textile management application.

The UI depends on `com.aarudh:textile-management-commons:0.0.1-SNAPSHOT`. Install the commons project locally first:

```bash
cd ../textile-management-commons
mvn install
cd ../textile-management-swing
mvn javafx:run
```

The client connects to `http://localhost:8080/api/v1` by default. Set `EXPORT_MANAGEMENT_API_URL` or the `export-management.api-url` Java system property to use another backend URL.
