# QQQ Multi-SPA Hosting Feature - Design Document

## Executive Summary

This document describes the architectural changes made to enable QQQ's Javalin-based server to host multiple Single Page Applications (SPAs) simultaneously, each potentially served from different paths. This feature was implemented in feature branch `feature/187-add-support-for-running-material-ui-frontend-from-hosted-paths-other-than`.

### ⚠️ CRITICAL KNOWN ISSUE: Deep Linking is Broken

**The current implementation does NOT properly support deep linking for multiple SPAs.** Users must enter each SPA at its root path (e.g., `/app/`) and cannot directly navigate to deep routes (e.g., `/app/users/123`). This is a **BLOCKER** issue that must be resolved before this feature is production-ready.

**Root Cause**: Javalin's `spaRoot.addFile()` API doesn't properly handle multiple SPAs because the static file handler returns 404 before the SPA root handler can serve index.html.

**Solution Required**: Implement custom wildcard route handlers that intelligently distinguish between static asset requests and SPA client-side routes. See "Solutions for Deep Linking" section for detailed implementation guidance.

## Overview
This document describes the architectural changes made to enable QQQ's Javalin-based server to host multiple Single Page Applications (SPAs) simultaneously, each potentially served from different paths. This feature was partially implemented in feature branch `feature/187-add-support-for-running-material-ui-frontend-from-hosted-paths-other-than`, but requires additional work to support deep linking properly.

## Business Problem
The original QQQ Javalin server implementation had a hardcoded assumption that only one SPA (the Material Dashboard frontend) would be served, and it would always be served from the root path (`/`). This limitation prevented:
- Hosting multiple SPAs in a single server instance
- Serving the Material Dashboard from non-root paths (e.g., `/app`, `/admin`)
- Serving additional static sites alongside the main SPA
- Implementing multi-tenant or multi-application architectures on a single server

## Solution Architecture

### Core Components

#### 1. QApplicationJavalinServer Enhancement
**File**: `qqq-middleware-javalin/src/main/java/com/kingsrook/qqq/middleware/javalin/QApplicationJavalinServer.java`

**Key Changes**:
- Added `frontendMaterialDashboardHostedPath` field (default: `"/"`) to allow configuring where the Material Dashboard is served
- Added fluent setter: `withFrontendMaterialDashboardHostedPath(String path)`
- Modified Javalin static file configuration to use the configurable hosted path instead of hardcoded `"/"`
- Added support for loading route providers from `QJavalinMetaData`
- Modified SPA root configuration to respect the custom hosted path

**Implementation Details**:
```java
// Lines 78, 140, 148, 155 in QApplicationJavalinServer.java
private String frontendMaterialDashboardHostedPath = "/";

config.staticFiles.add(staticFileConfig ->
{
   staticFileConfig.hostedPath = this.frontendMaterialDashboardHostedPath;
   staticFileConfig.directory = "/material-dashboard";
});

config.spaRoot.addFile(this.frontendMaterialDashboardHostedPath, "material-dashboard/index.html");
```

#### 2. QJavalinRouteProvider Abstract Base Class
**File**: `qqq-middleware-javalin/src/main/java/com/kingsrook/qqq/middleware/javalin/QJavalinRouteProvider.java`

**Purpose**: Provides a plugin architecture for adding custom routes to the Javalin server.

**Key Methods**:
- `setQInstance(QInstance)` - For initial setup and hot-swapping
- `getJavalinEndpointGroup()` - Returns endpoint definitions (optional)
- `acceptJavalinConfig(JavalinConfig)` - Configure routes during server boot
- `acceptJavalinService(Javalin)` - Configure before/after handlers

#### 3. JavalinRouteProviderMetaData
**File**: `qqq-middleware-javalin/src/main/java/com/kingsrook/qqq/middleware/javalin/metadata/JavalinRouteProviderMetaData.java`

**Purpose**: Metadata class for declaratively defining route providers in the QInstance.

**Key Fields**:
- `hostedPath` - URL path where content is served (e.g., `/app`, `/public`)
- `spaRootPath` - Path for SPA root fallback routing
- `spaRootFile` - Specific file to serve as SPA entry point
- `fileSystemPath` - Physical/classpath location of files to serve
- `processName` - Name of QQQ process to handle requests (for dynamic routing)
- `methods` - HTTP methods to handle (GET, POST, PUT, etc.)
- `routeAuthenticator` - Optional authentication handler via QCodeReference

#### 4. SimpleFileSystemDirectoryRouter
**File**: `qqq-middleware-javalin/src/main/java/com/kingsrook/qqq/middleware/javalin/routeproviders/SimpleFileSystemDirectoryRouter.java`

**Purpose**: Route provider implementation for serving static files and SPAs from the filesystem or classpath.

**Key Features**:
- Supports loading from filesystem (EXTERNAL) or JAR (CLASSPATH)
- System property `qqq.javalin.enableStaticFilesFromJar` toggles load source
- Optional authentication via `RouteAuthenticatorInterface`
- SPA root configuration support for single-page apps
- Before/after handlers for authentication and context management

**Implementation Highlights**:
```java
// Lines 207-211 in SimpleFileSystemDirectoryRouter.java
if(this.getSpaRootPath() != null && !this.getSpaRootPath().isEmpty())
{
   config.spaRoot.addFile(this.spaRootPath, this.spaRootFile);
}
config.staticFiles.add(this::handleJavalinStaticFileConfig);
```

#### 5. ProcessBasedRouter
**File**: `qqq-middleware-javalin/src/main/java/com/kingsrook/qqq/middleware/javalin/routeproviders/ProcessBasedRouter.java`

**Purpose**: Route provider that delegates request handling to QQQ processes, enabling dynamic content generation.

**Key Features**:
- Routes HTTP requests to named QQQ processes
- Supports multiple HTTP methods (GET, POST, PUT, PATCH, DELETE)
- Optional authentication
- Passes request context (path, method, params, headers, cookies) to process
- Process can return:
  - String response (`responseString`)
  - Byte array (`responseBytes`)
  - Redirect URL (`redirectURL`)
  - Storage input stream (`responseStorageInput`)
  - Custom headers (`responseHeaders`)
  - Status code (`statusCode`)

**Process Payload Structure** (`ProcessBasedRouterPayload`):
- `path` - Request path
- `method` - HTTP method
- `pathParams` - Path parameters map
- `queryParams` - Query parameters map
- `formParams` - Form parameters map
- `cookies` - Cookie map
- `requestHeaders` - Request headers map

#### 6. QJavalinMetaData Enhancement
**File**: `qqq-middleware-javalin/src/main/java/com/kingsrook/qqq/backend/javalin/QJavalinMetaData.java`

**Key Addition**:
- `routeProviders` field - List of `JavalinRouteProviderMetaData`
- Fluent methods: `withRouteProvider(...)` and `withRouteProviders(...)`

### Integration Flow

```
QApplicationJavalinServer.start()
    ├── Load QInstance
    ├── Extract QJavalinMetaData from QInstance
    ├── Create route providers from metadata
    │   ├── SimpleFileSystemDirectoryRouter (for static sites/SPAs)
    │   └── ProcessBasedRouter (for dynamic content)
    ├── Configure Javalin with:
    │   ├── Material Dashboard at configurable path
    │   ├── Legacy unversioned middleware
    │   ├── Versioned middleware APIs
    │   └── Additional route providers
    └── Start server
```

## Usage Examples

### Example 1: Serving Material Dashboard from Custom Path

```java
new QApplicationJavalinServer(application)
   .withPort(8080)
   .withFrontendMaterialDashboardHostedPath("/app")
   .start();
```

Result: Material Dashboard accessible at `http://localhost:8080/app/`

### Example 2: Adding Multiple SPAs via Metadata

```java
QInstance qInstance = new QInstance();

QJavalinMetaData javalinMetaData = new QJavalinMetaData()
   .withRouteProvider(new JavalinRouteProviderMetaData()
      .withHostedPath("/public")
      .withSpaRootPath("/public")
      .withSpaRootFile("public-site/index.html")
      .withFileSystemPath("public-site"))
   
   .withRouteProvider(new JavalinRouteProviderMetaData()
      .withHostedPath("/admin")
      .withSpaRootPath("/admin")
      .withSpaRootFile("admin-site/index.html")
      .withFileSystemPath("admin-site")
      .withRouteAuthenticator(new QCodeReference(MyAuthenticator.class)));

qInstance.withSupplementalMetaData(javalinMetaData);
```

Result: 
- Public SPA at `http://localhost:8080/public/`
- Admin SPA (authenticated) at `http://localhost:8080/admin/`

### Example 3: Dynamic Content via Process Router

```java
new JavalinRouteProviderMetaData()
   .withHostedPath("/api/custom/<resourceId>")
   .withProcessName("customApiProcess")
   .withMethods(List.of("GET", "POST", "PUT", "DELETE"))
   .withRouteAuthenticator(new QCodeReference(ApiAuthenticator.class))
```

Process implementation receives request context and returns response.

### Example 4: Programmatic Route Provider

```java
new QApplicationJavalinServer(application)
   .withPort(8080)
   .withAdditionalRouteProvider(
      new SimpleFileSystemDirectoryRouter("/docs", "documentation/")
         .withSpaRootPath("/docs")
         .withSpaRootFile("documentation/index.html")
   )
   .start();
```

## Authentication Support

Both `SimpleFileSystemDirectoryRouter` and `ProcessBasedRouter` support optional authentication via `RouteAuthenticatorInterface`:

```java
public interface RouteAuthenticatorInterface
{
   boolean authenticateRequest(Context context) throws QException;
}
```

Example implementation (`SimpleRouteAuthenticator`):
- Checks for valid session or authorization header
- Redirects unauthenticated requests to login/session creation
- Returns `true` if authenticated, `false` to skip remaining handlers

## Technical Considerations

### 1. Static File Loading Modes
- **EXTERNAL** (default): Load from filesystem at runtime
- **CLASSPATH**: Load from JAR resources
- Toggle via system property: `qqq.javalin.enableStaticFilesFromJar=true`

### 2. SPA Routing
For proper SPA support (client-side routing), both components are needed:
- `staticFiles.add(...)` - Serves static assets
- `spaRoot.addFile(...)` - Fallback for client-side routes

Without `spaRoot` configuration, 404s occur on deep-linked SPA routes.

### 3. Path Resolution
- Hosted paths should start with `/`
- Filesystem paths should NOT start with `/` for classpath resources
- Path parameters in hosted paths use `<paramName>` syntax (e.g., `/api/<userId>/profile`)

### 4. Hot Swapping
The route providers support QInstance hot-swapping during development:
```java
.withHotSwapCustomizer(qInstance -> {
   // Custom logic after reload
})
```

### 5. Context Management
Route providers properly manage QContext lifecycle:
- Initialize context before handling
- Clear context after handling
- Support authentication checks

## Migration Guide for Newer Codebase

### Prerequisites
1. Identify target branch/version (4+ versions newer than this branch)
2. Verify Javalin version compatibility (likely 5.x or 6.x)
3. Check for breaking changes in Javalin's static file and SPA root APIs

### Implementation Steps

#### Step 1: Update QApplicationJavalinServer
1. Add `frontendMaterialDashboardHostedPath` field with default `"/"`
2. Add fluent setter `withFrontendMaterialDashboardHostedPath(String)`
3. Modify static file configuration to use the variable path
4. Update SPA root configuration to use the variable path
5. Add support for loading route providers from `QJavalinMetaData`

#### Step 2: Create/Update QJavalinRouteProvider
1. Create abstract base class with three lifecycle methods:
   - `setQInstance(QInstance)`
   - `acceptJavalinConfig(JavalinConfig)`
   - `acceptJavalinService(Javalin)`
2. Optional: `getJavalinEndpointGroup()`

#### Step 3: Create JavalinRouteProviderMetaData
1. Implement as `QMetaDataObject`
2. Add fields: `hostedPath`, `spaRootPath`, `spaRootFile`, `fileSystemPath`, `processName`, `methods`, `routeAuthenticator`
3. Add fluent setters for all fields

#### Step 4: Implement SimpleFileSystemDirectoryRouter
1. Extend `QJavalinRouteProvider`
2. Accept `JavalinRouteProviderMetaData` in constructor
3. Implement static file configuration based on system property
4. **CRITICAL**: Implement custom SPA routing handler that properly handles deep links
   - Do NOT rely solely on `spaRoot.addFile()` - it doesn't work for multiple SPAs
   - Use wildcard routes or custom handlers to catch unmatched paths
   - Distinguish between static assets (.js, .css, images) and SPA routes
   - Serve index.html for non-asset requests under the SPA path
5. Add authentication support via before handlers

#### Step 5: Implement ProcessBasedRouter
1. Extend `QJavalinRouteProvider`
2. Accept `JavalinRouteProviderMetaData` in constructor
3. Create endpoint group based on configured methods
4. Create `ProcessBasedRouterPayload` class with request context
5. Run QQQ process and handle response types
6. Add authentication support

#### Step 6: Update QJavalinMetaData
1. Add `routeProviders` field
2. Add `withRouteProvider(...)` and `withRouteProviders(...)`

#### Step 7: Integration Points
In `QApplicationJavalinServer.start()`:
```java
QJavalinMetaData javalinMetaData = getJavalinMetaDataToUse(qInstance);
if(javalinMetaData != null)
{
   addRouteProvidersFromMetaData(javalinMetaData);
}
```

#### Step 8: Testing
1. Test Material Dashboard at root path (default behavior)
2. Test Material Dashboard at custom path (e.g., `/app`)
3. Test multiple static sites from filesystem
4. Test multiple static sites from JAR/classpath
5. **CRITICAL**: Test deep linking for ALL SPAs:
   - Navigate directly to `/app/users/123` (should serve SPA index.html, not 404)
   - Navigate directly to `/admin/settings/profile` (should serve SPA index.html, not 404)
   - Verify static assets still load (e.g., `/app/assets/app.js` should load the JS file, not index.html)
   - Test with and without trailing slashes
   - Test with query parameters (e.g., `/app/users?filter=active`)
   - Test with hash fragments (e.g., `/app#section`)
6. Test process-based routing with various HTTP methods
7. Test authentication on protected routes
8. Test hot swapping with route providers
9. Test conflict scenarios (overlapping paths, SPA vs API routes)

### Known Issues and Edge Cases

### CRITICAL ISSUE: Deep Linking Does Not Work for Multiple SPAs

**Problem**: 
The current implementation in this branch does NOT properly support deep linking for multiple SPAs. Users must enter each SPA at its root path and then use client-side routing. Direct navigation to deep routes (e.g., `/app/users/123`) returns 404 instead of serving the SPA's index.html.

**Root Cause**:
Javalin's `spaRoot.addFile(path, file)` API works as a "fancy 404 mapper" that only catches unmatched routes under a specific root path. However, the implementation has limitations:

1. **Single SPA Scenario (Works)**: 
   - Material Dashboard at `/` with `spaRoot.addFile("/", "index.html")`
   - Deep link `/app/users/123` → 404 → caught by spaRoot → serves index.html ✅

2. **Multiple SPA Scenario (Broken)**:
   - SPA A at `/app` with `spaRoot.addFile("/app", "index.html")`
   - SPA B at `/admin` with `spaRoot.addFile("/admin", "index.html")`
   - Deep link `/app/users/123` → 404 → spaRoot checks `/app` prefix → but static file handler already claimed the path → 404 ❌

**Why It Fails**:
The order of operations in Javalin is:
1. Match explicit endpoints (API routes)
2. Serve static files
3. Fall back to spaRoot handlers

When a static file directory is configured at `/app`, Javalin's static file handler intercepts ALL `/app/*` requests. If the file doesn't exist, it returns 404 BEFORE the spaRoot handler gets a chance to serve index.html.

### Solutions for Deep Linking

#### Solution 1: Custom Handler (Recommended)
Instead of using `spaRoot.addFile()`, implement a custom handler that explicitly handles SPA routing.

**Updated SimpleFileSystemDirectoryRouter Implementation**:

```java
@Override
public void acceptJavalinService(Javalin service) {
    // Only add SPA handler if this is configured as an SPA
    if (spaRootFile != null && StringUtils.hasContent(spaRootPath)) {
        // Create wildcard path for catching all routes under this SPA
        String wildcardPath = spaRootPath.endsWith("/") 
            ? spaRootPath + "*" 
            : spaRootPath + "/*";
        
        // Register a GET handler that runs AFTER static file handling
        service.get(wildcardPath, ctx -> {
            String requestPath = ctx.path();
            
            // Check if this looks like a static asset request
            if (isStaticAssetRequest(requestPath)) {
                // Let Javalin's static file handler deal with it
                // If it 404s, that's fine - the asset is missing
                return;
            }
            
            // This appears to be a SPA route - serve index.html
            LOG.debug("Serving SPA index for client-side route", 
                logPair("path", requestPath), 
                logPair("spaRoot", spaRootPath));
            
            try {
                // Load index.html from classpath or filesystem
                InputStream indexStream = loadSpaIndex();
                if (indexStream != null) {
                    String indexHtml = IOUtils.toString(indexStream, StandardCharsets.UTF_8);
                    ctx.html(indexHtml);
                    ctx.status(200);
                } else {
                    LOG.error("Could not load SPA index file", 
                        logPair("spaRootFile", spaRootFile));
                    ctx.status(404);
                }
            } catch (IOException e) {
                LOG.error("Error serving SPA index", e);
                ctx.status(500);
            }
        });
    }
    
    // Set up authentication before/after handlers
    String javalinPath = hostedPath;
    if(!javalinPath.endsWith("/")) {
        javalinPath += "/";
    }
    javalinPath += "<subPath>";
    
    service.before(javalinPath, this::before);
    service.after(javalinPath, this::after);
}

/**
 * Determines if a request path looks like a static asset.
 * Returns true for common asset file extensions.
 */
private boolean isStaticAssetRequest(String path) {
    // Common web asset extensions
    String[] assetExtensions = {
        ".js", ".css", ".map",                    // Code
        ".png", ".jpg", ".jpeg", ".gif", ".svg", ".ico", ".webp",  // Images
        ".woff", ".woff2", ".ttf", ".eot", ".otf",  // Fonts
        ".json", ".xml",                          // Data
        ".mp4", ".webm", ".ogg",                  // Video
        ".mp3", ".wav"                            // Audio
    };
    
    String lowerPath = path.toLowerCase();
    for (String ext : assetExtensions) {
        if (lowerPath.endsWith(ext)) {
            return true;
        }
    }
    
    // Also check for common asset path patterns
    if (lowerPath.contains("/assets/") || 
        lowerPath.contains("/static/") || 
        lowerPath.contains("/public/")) {
        return true;
    }
    
    return false;
}

/**
 * Loads the SPA index.html from the configured location.
 */
private InputStream loadSpaIndex() {
    if (loadStaticFilesFromJar) {
        // Load from classpath
        return getClass().getClassLoader().getResourceAsStream(spaRootFile);
    } else {
        // Load from filesystem
        URL resource = getClass().getClassLoader().getResource(fileSystemPath);
        if (resource != null) {
            try {
                File indexFile = new File(resource.getFile(), 
                    spaRootFile.replace(fileSystemPath + "/", ""));
                if (indexFile.exists()) {
                    return new FileInputStream(indexFile);
                }
            } catch (IOException e) {
                LOG.error("Error loading SPA index from filesystem", e);
            }
        }
    }
    return null;
}
```

**Key Improvements**:
1. Uses wildcard route (`/app/*`) instead of `spaRoot.addFile()`
2. Distinguishes assets from SPA routes using file extensions
3. Only serves index.html for non-asset requests
4. Properly logs for debugging
5. Works with both classpath and filesystem loading

#### Solution 2: Wildcard Route with Priority
Use Javalin's routing with a lower priority wildcard handler:

```java
// In SimpleFileSystemDirectoryRouter
@Override
public void acceptJavalinService(Javalin service) {
    String wildcardPath = hostedPath.endsWith("/") 
        ? hostedPath + "*" 
        : hostedPath + "/*";
    
    // Add a wildcard GET handler AFTER static files are configured
    // This catches any unmatched routes under our path
    service.get(wildcardPath, ctx -> {
        // Serve index.html for SPA routing
        if (spaRootFile != null) {
            InputStream is = getClass().getClassLoader()
                .getResourceAsStream(spaRootFile);
            if (is != null) {
                ctx.html(IOUtils.toString(is, StandardCharsets.UTF_8));
            }
        }
    });
}
```

#### Solution 3: Custom Javalin Plugin
Create a custom Javalin plugin that integrates deeply with the routing system:

```java
public class MultiSPAPlugin implements Plugin {
    private final Map<String, String> spaRoots = new HashMap<>();
    
    public void addSPA(String rootPath, String indexFile) {
        spaRoots.put(rootPath, indexFile);
    }
    
    @Override
    public void onStart(JavalinConfig config) {
        // Register a handler that runs after static files
        // but has logic to detect SPA routes
    }
}
```

#### Solution 4: Nginx/Reverse Proxy Pattern (Production)
For production environments, use a reverse proxy with proper SPA routing:

```nginx
location /app/ {
    try_files $uri $uri/ /app/index.html;
}

location /admin/ {
    try_files $uri $uri/ /admin/index.html;
}
```

### Other Edge Cases

1. **Overlapping Paths**: Define more specific paths before generic ones
2. **Missing Resources**: Log warnings but don't crash server
3. **Authentication Redirects**: Ensure redirect URLs are valid
4. **Charset Issues**: There's a fix for `charset=null` in response headers (see lines 287-298 in QApplicationJavalinServer)
5. **Static Asset Detection**: Need to distinguish between SPA routes and static asset requests (js, css, images)

## Testing Artifacts

Test cases are located in:
- `qqq-middleware-javalin/src/test/java/com/kingsrook/qqq/middleware/javalin/QApplicationJavalinServerTest.java`

Key test scenarios:
- Material Dashboard at default path
- Material Dashboard at custom path `/app`
- Static file serving (filesystem and JAR)
- Process-based routing (multiple HTTP methods)
- Authenticated routes (static and dynamic)
- Hot swapping

Test resources:
- `qqq-middleware-javalin/src/test/resources/material-dashboard/`
- `qqq-middleware-javalin/src/test/resources/static-site/`

## Alternative Solutions

### Considered Alternatives

#### 1. Reverse Proxy (e.g., Nginx)
**Pros**:
- Industry standard pattern
- Better performance for static files
- SSL termination
- Load balancing

**Cons**:
- Additional infrastructure complexity
- Not suitable for embedded/single-JAR deployments
- Configuration outside application control

**Recommendation**: Consider for production deployments, but this feature enables development and embedded scenarios.

#### 2. Separate Server Instances
**Pros**:
- Complete isolation
- Independent scaling
- Simpler configuration per instance

**Cons**:
- Resource overhead
- Port management complexity
- Not suitable for embedded scenarios

**Recommendation**: Valid for microservices architecture, but this feature serves different use cases.

#### 3. Javalin 5.x/6.x Native Multi-SPA Support
**Note**: Verify if newer Javalin versions have built-in improvements for this use case.

**Action Items**:
- Review Javalin changelog for versions 5.x and 6.x
- Check if `spaRoot.addHandler()` or similar APIs have been enhanced
- Evaluate if native support could simplify implementation

## Implementation Requirements for New Codebase

### MUST-HAVE: Deep Linking Support
The new implementation MUST support deep linking properly. This is not optional - without it, the multi-SPA feature is severely limited in usability.

**Acceptance Criteria**:
- Users can bookmark and directly navigate to any route within any SPA
- Browser refresh on a deep route works correctly
- Static assets (JS, CSS, images) still load properly
- No 404 errors for valid SPA client-side routes

**Implementation Approach** (choose one):
1. **Custom Handler Pattern**: Implement a smart handler that detects asset vs route requests
2. **Wildcard Routes**: Use Javalin's routing with proper precedence
3. **Javalin Plugin**: Create a reusable plugin for multi-SPA support
4. **Reverse Proxy**: Document that production deployments should use Nginx/Apache

**Recommendation**: Start with Custom Handler Pattern (Solution 1) as it gives the most control and is self-contained within QQQ.

## Questions for Clarification

Before implementing in the newer codebase, please clarify:

1. **Javalin Version**: What version of Javalin is used in the target branch? Are there API changes that affect static file or SPA routing?

2. **QJavalinRouteProvider**: Is there already an interface or abstract class for route providers, or should we create it from scratch?

3. **Supplemental Metadata**: Is the `QSupplementalInstanceMetaData` pattern still used in the newer codebase?

4. **Authentication**: Are there new authentication patterns or interfaces we should integrate with?

5. **Testing Strategy**: Should we maintain backward compatibility with single-SPA deployments, or is this a breaking change?

6. **Priority Features**: Which aspects are most critical?
   - Material Dashboard at custom paths?
   - Multiple static SPAs?
   - Process-based dynamic routing?
   - All of the above?

7. **Configuration Preferences**: Should configuration be:
   - Primarily programmatic (fluent API)?
   - Primarily declarative (metadata)?
   - Mixed approach (as in this branch)?

8. **Deep Linking Priority**: How critical is fixing the deep linking issue?
   - **BLOCKER**: Must be fixed before any release
   - **HIGH**: Should be fixed, but workarounds acceptable
   - **MEDIUM**: Nice to have, document limitations
   - **Recommendation from analysis**: This should be BLOCKER priority

9. **Asset Detection Strategy**: How should the system distinguish SPA routes from asset requests?
   - **File extension matching** (e.g., `.js`, `.css`, `.png` = assets)
   - **Configure asset paths explicitly** (e.g., `/app/assets/*` = assets, everything else = SPA routes)
   - **Check filesystem** (if file exists on disk, serve it; otherwise serve index.html)
   - **Combination approach** (recommended)

## Technical Reference for Implementation

### Required Dependencies

From `qqq-middleware-javalin/pom.xml`:

```xml
<properties>
    <kotlin.version>1.9.10</kotlin.version>
    <javalin.version>6.6.0</javalin.version>
</properties>

<dependencies>
    <dependency>
        <groupId>io.javalin</groupId>
        <artifactId>javalin</artifactId>
        <version>${javalin.version}</version>
    </dependency>
    <dependency>
        <groupId>org.jetbrains.kotlin</groupId>
        <artifactId>kotlin-stdlib</artifactId>
        <version>${kotlin.version}</version>
    </dependency>
</dependencies>
```

**Note**: This branch uses Javalin 6.6.0. Verify API compatibility with your target version.

### Required Imports

For implementing the route providers, you'll need:

```java
// Core QQQ imports
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.StringUtils;

// Javalin imports
import io.javalin.Javalin;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import io.javalin.http.staticfiles.Location;
import io.javalin.http.staticfiles.StaticFileConfig;

// For file handling
import java.net.URL;
import java.io.InputStream;
import java.io.FileInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

// Apache Commons (for file operations)
import org.apache.commons.io.IOUtils;

// Logging
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;
```

### QQQ Logging Pattern

QQQ uses a custom logging framework. Example usage:

```java
private static final QLogger LOG = QLogger.getLogger(YourClass.class);

// Standard log
LOG.info("Message", logPair("key1", value1), logPair("key2", value2));

// Debug log
LOG.debug("Debug message", logPair("path", requestPath));

// Error log
LOG.error("Error message", exception, logPair("context", value));

// Warning log
LOG.warn("Warning message", logPair("field", fieldName));
```

### File Structure

Expected package structure:
```
qqq-middleware-javalin/
├── src/main/java/com/kingsrook/qqq/
│   ├── backend/javalin/
│   │   └── QJavalinMetaData.java
│   └── middleware/javalin/
│       ├── QApplicationJavalinServer.java
│       ├── QJavalinRouteProvider.java (abstract)
│       ├── metadata/
│       │   └── JavalinRouteProviderMetaData.java
│       └── routeproviders/
│           ├── SimpleFileSystemDirectoryRouter.java
│           ├── ProcessBasedRouter.java
│           ├── ProcessBasedRouterPayload.java
│           └── authentication/
│               ├── RouteAuthenticatorInterface.java
│               └── SimpleRouteAuthenticator.java (example)
└── src/test/resources/
    ├── material-dashboard/
    │   ├── index.html
    │   └── dashboard.html
    └── static-site/
        └── foo.html
```

### ProcessBasedRouterPayload Complete Structure

```java
public class ProcessBasedRouterPayload extends QProcessPayload {
    // Request context
    private String                    path;          // e.g., "/api/users/123"
    private String                    method;        // e.g., "GET", "POST"
    private Map<String, String>       pathParams;   // e.g., {"userId": "123"}
    private Map<String, List<String>> queryParams;  // e.g., {"filter": ["active"]}
    private Map<String, List<String>> formParams;   // Form data
    private Map<String, String>       cookies;      // Request cookies
    private Map<String, List<String>> requestHeaders; // Request headers (not in current impl but should add)

    // Response configuration
    private Integer             statusCode;         // e.g., 200, 404, 500
    private String              redirectURL;        // For 302/301 redirects
    private Map<String, String> responseHeaders;    // Custom response headers
    private String              responseString;     // Text response
    private byte[]              responseBytes;      // Binary response
    // Note: responseStorageInput also supported in ProcessBasedRouter
    
    // ... getters, setters, fluent setters for all fields
}
```

### Javalin Configuration Lifecycle

Understanding the Javalin configuration lifecycle is critical:

```java
// 1. CREATE phase - in Javalin.create() callback
Javalin.create(config -> {
    // Configure static files
    config.staticFiles.add(staticFileConfig -> { ... });
    
    // Configure SPA roots (problematic for multiple SPAs!)
    config.spaRoot.addFile("/path", "index.html");
    
    // Configure routes via apiBuilder
    config.router.apiBuilder(() -> { ... });
});

// 2. POST-CREATE phase - after Javalin object exists
Javalin service = Javalin.create(config -> { ... });

// Now you can add route handlers directly
service.get("/path/*", handler);
service.before("/path/*", beforeHandler);
service.after("/path/*", afterHandler);

// 3. START phase
service.start(port);
```

**Key Insight**: The deep linking fix requires adding handlers in phase 2 (post-create), not phase 1 (config), because you need to register handlers with proper precedence AFTER static file configuration.

### RouteAuthenticatorInterface

```java
public interface RouteAuthenticatorInterface {
    /**
     * Authenticate a request.
     * @return true if authenticated, false to skip remaining handlers
     * @throws QException if authentication fails with error
     */
    boolean authenticateRequest(Context context) throws QException;
}
```

Example implementation pattern:
```java
public class SimpleRouteAuthenticator implements RouteAuthenticatorInterface {
    private static final QLogger LOG = QLogger.getLogger(SimpleRouteAuthenticator.class);
    
    @Override
    public boolean authenticateRequest(Context context) throws QException {
        // Check for valid session or auth header
        QSession session = ExecutorSessionUtils.getSessionFromContext(context);
        
        if (session != null && session.getUser() != null) {
            return true; // Authenticated
        }
        
        // Redirect to login
        context.redirect("/createMockSession?redirect=" + context.path());
        context.status(302);
        return false; // Not authenticated
    }
}
```

### QContext Lifecycle Pattern

QQQ uses a thread-local context pattern:

```java
// Initialize context (usually in before handler)
QContext.init(qInstance, new QSystemUserSession());

try {
    // Do work with QContext available
    // ...
} finally {
    // ALWAYS clear context (usually in after handler)
    QContext.clear();
}
```

### Testing Utilities

Key test patterns from `QApplicationJavalinServerTest.java`:

```java
// 1. Start server
javalinServer = new QApplicationJavalinServer(application)
    .withPort(PORT)
    .withFrontendMaterialDashboardHostedPath("/app")
    .withAdditionalRouteProvider(new SimpleFileSystemDirectoryRouter(...))
    .start();

// 2. Make requests
HttpResponse<String> response = Unirest.get("http://localhost:" + PORT + "/app/users/123").asString();

// 3. Verify response
assertEquals(200, response.getStatus());
assertThat(response.getBody()).contains("expected content");

// 4. Cleanup
@AfterEach
void afterEach() {
    javalinServer.stop();
}
```

### Deep Linking Test Scenarios

**CRITICAL**: These tests MUST pass for the feature to be production-ready:

```java
@Test
void testDeepLinkingInMultipleSPAs() throws Exception {
    // Setup: Two SPAs at different paths
    javalinServer = new QApplicationJavalinServer(application)
        .withPort(PORT)
        .withAdditionalRouteProvider(new SimpleFileSystemDirectoryRouter("/app", "app-spa/")
            .withSpaRootPath("/app")
            .withSpaRootFile("app-spa/index.html"))
        .withAdditionalRouteProvider(new SimpleFileSystemDirectoryRouter("/admin", "admin-spa/")
            .withSpaRootPath("/admin")
            .withSpaRootFile("admin-spa/index.html"))
        .start();

    // Test 1: Deep link in first SPA
    HttpResponse<String> response1 = Unirest.get("http://localhost:" + PORT + "/app/users/123").asString();
    assertEquals(200, response1.getStatus());
    assertTrue(response1.getBody().contains("<html")); // Should serve index.html
    assertFalse(response1.getBody().contains("404")); // Should NOT be 404 page
    
    // Test 2: Deep link in second SPA
    HttpResponse<String> response2 = Unirest.get("http://localhost:" + PORT + "/admin/settings/profile").asString();
    assertEquals(200, response2.getStatus());
    assertTrue(response2.getBody().contains("<html"));
    
    // Test 3: Static asset should still load (NOT serve index.html)
    HttpResponse<String> response3 = Unirest.get("http://localhost:" + PORT + "/app/assets/app.js").asString();
    assertTrue(response3.getBody().startsWith("function") || response3.getBody().startsWith("//") 
        || response3.getStatus() == 404); // Either JS file or 404, but NOT index.html
    assertFalse(response3.getBody().contains("<html>")); // Should NOT serve index.html for .js files
    
    // Test 4: Deep link with query params
    HttpResponse<String> response4 = Unirest.get("http://localhost:" + PORT + "/app/search?q=test").asString();
    assertEquals(200, response4.getStatus());
    assertTrue(response4.getBody().contains("<html"));
    
    // Test 5: Deep link with multiple path segments
    HttpResponse<String> response5 = Unirest.get("http://localhost:" + PORT + "/app/users/123/edit/profile").asString();
    assertEquals(200, response5.getStatus());
    assertTrue(response5.getBody().contains("<html"));
    
    // Test 6: Root path of SPA still works
    HttpResponse<String> response6 = Unirest.get("http://localhost:" + PORT + "/app/").asString();
    assertEquals(200, response6.getStatus());
    assertTrue(response6.getBody().contains("<html"));
}

@Test
void testStaticAssetDetection() throws Exception {
    javalinServer = new QApplicationJavalinServer(application)
        .withPort(PORT)
        .withAdditionalRouteProvider(new SimpleFileSystemDirectoryRouter("/app", "app-spa/")
            .withSpaRootPath("/app")
            .withSpaRootFile("app-spa/index.html"))
        .start();
    
    // These should NOT serve index.html (even if 404)
    String[] assetPaths = {
        "/app/assets/main.js",
        "/app/css/styles.css",
        "/app/images/logo.png",
        "/app/fonts/roboto.woff2",
        "/app/static/data.json"
    };
    
    for (String path : assetPaths) {
        HttpResponse<String> response = Unirest.get("http://localhost:" + PORT + path).asString();
        assertFalse(response.getBody().contains("<!DOCTYPE html>") || response.getBody().contains("<html"),
            "Asset path " + path + " should not serve index.html");
    }
    
    // These SHOULD serve index.html (SPA routes)
    String[] spaRoutes = {
        "/app/users",
        "/app/users/123",
        "/app/settings",
        "/app/profile/edit"
    };
    
    for (String path : spaRoutes) {
        HttpResponse<String> response = Unirest.get("http://localhost:" + PORT + path).asString();
        assertEquals(200, response.getStatus(), "SPA route " + path + " should return 200");
        assertTrue(response.getBody().contains("<html"), 
            "SPA route " + path + " should serve index.html");
    }
}

@Test
void testSPAWithTrailingSlash() throws Exception {
    javalinServer = new QApplicationJavalinServer(application)
        .withPort(PORT)
        .withAdditionalRouteProvider(new SimpleFileSystemDirectoryRouter("/app", "app-spa/")
            .withSpaRootPath("/app")
            .withSpaRootFile("app-spa/index.html"))
        .start();
    
    // Both should work
    HttpResponse<String> withSlash = Unirest.get("http://localhost:" + PORT + "/app/users/").asString();
    HttpResponse<String> withoutSlash = Unirest.get("http://localhost:" + PORT + "/app/users").asString();
    
    assertEquals(200, withSlash.getStatus());
    assertEquals(200, withoutSlash.getStatus());
    assertTrue(withSlash.getBody().contains("<html"));
    assertTrue(withoutSlash.getBody().contains("<html"));
}
```

### Common QQQ Utility Classes

You'll need these QQQ utilities:

- `StringUtils.hasContent(String)` - Null-safe string check
- `CollectionUtils.nonNullList(List)` - Returns empty list if null
- `CollectionUtils.nullSafeHasContents(List)` - Check if list has items
- `ValueUtils.getValueAsString(Object)` - Safe string conversion
- `ClassPathUtils.clearTopLevelClassCache()` - For hot-swapping

### Critical Implementation Details

1. **Static File vs SPA Handler Order**: Static file handlers run BEFORE SPA root handlers in Javalin's request lifecycle. This is why `spaRoot.addFile()` doesn't work for multiple SPAs.

2. **Handler Registration Timing**: Route handlers added via `service.get()` run at a different priority than `config.router.apiBuilder()`. Use this to your advantage for the deep linking fix.

3. **Resource Loading**: The `Location.CLASSPATH` vs `Location.EXTERNAL` distinction:
   - `CLASSPATH`: Load from JAR resources (production)
   - `EXTERNAL`: Load from filesystem (development)
   
4. **Context Cleanup**: ALWAYS clear `QContext` in finally blocks or after handlers to prevent thread-local memory leaks.

5. **System Properties**: 
   - `qqq.javalin.hotSwapInstance=true` - Enable hot swapping
   - `qqq.javalin.enableStaticFilesFromJar=true` - Load from JAR instead of filesystem

## Commit History Reference

Key commits in chronological order:
1. `010b64a0` - Added test resources for hosted paths
2. `9cb401a2` - Added support for overriding Material Dashboard hosted path
3. `6262974a` - Added full SPA support in route provider metadata

## Quick Start Guide for Implementation

If you're implementing this feature in a newer codebase, follow this path:

### Phase 1: Core Infrastructure (Foundation)
1. ✅ Add `frontendMaterialDashboardHostedPath` to `QApplicationJavalinServer`
2. ✅ Create `QJavalinRouteProvider` abstract base class
3. ✅ Create `JavalinRouteProviderMetaData` class
4. ✅ Update `QJavalinMetaData` to support route providers

### Phase 2: Basic Multi-SPA (Without Deep Linking)
5. ✅ Implement `SimpleFileSystemDirectoryRouter` (basic version)
6. ✅ Implement `ProcessBasedRouter`
7. ✅ Wire up route provider loading in server startup
8. ✅ Test basic functionality (static files, top-level navigation)

### Phase 3: Deep Linking Fix (CRITICAL)
9. ⚠️ **Implement custom SPA route handler in `SimpleFileSystemDirectoryRouter`**
10. ⚠️ Add `isStaticAssetRequest()` logic
11. ⚠️ Add `loadSpaIndex()` method
12. ⚠️ Register wildcard route handler in `acceptJavalinService()`
13. ⚠️ **Comprehensive testing of deep linking scenarios**

### Phase 4: Polish
14. Add authentication support
15. Add comprehensive logging
16. Performance testing
17. Documentation

**Do NOT skip Phase 3** - without it, the feature is not production-ready!

## Summary

This feature aims to transform QQQ's Javalin server from a single-SPA architecture to a flexible multi-SPA platform capable of:
- Hosting multiple SPAs at different paths
- Serving static sites alongside dynamic APIs
- Supporting both filesystem and JAR-based deployments
- Providing pluggable authentication
- Enabling hot-swapping for development

**Current Status**: The foundation is implemented but **deep linking is broken**. The implementation is clean, well-tested, and follows QQQ's existing patterns, but requires the critical deep linking fix (Phase 3) before it can extend capabilities significantly in production environments.
