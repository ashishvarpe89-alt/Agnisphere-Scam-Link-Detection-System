# Agnispere ASP.NET Core Backend

Required stack:

- ASP.NET Core MVC (.NET 8)
- C#
- SQL Server
- ADO.NET
- No Entity Framework

## Setup

1. Install .NET 8 SDK.
2. Create the SQL Server database using `Database/schema.sql`.
3. Set configuration in `appsettings.json`, user secrets, or environment variables.

Environment variable examples:

```powershell
$env:ConnectionStrings__DefaultConnection="Server=localhost\SQLEXPRESS02;Database=AgnispereBlockingSystem;Trusted_Connection=True;TrustServerCertificate=True"
$env:Twilio__AccountSid="AC..."
$env:Twilio__AuthToken="..."
$env:Twilio__StudioFlowSid="FW..."
$env:Twilio__CallerNumber="+1234567890"
```

## Run

```powershell
dotnet restore
dotnet run --project backend-dotnet
```

The Android app can call:

```text
POST http://10.0.2.2:8787/api/emergency/call-all
GET  http://10.0.2.2:8787/health
```

Verify the backend in a browser:

`	ext
http://localhost:8787/
http://localhost:8787/health
` 

The health response confirms whether SQL Server is reachable. The Android emulator uses http://10.0.2.2:8787 instead of localhost.

