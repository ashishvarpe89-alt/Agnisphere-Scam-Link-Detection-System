namespace Agnispere.Backend.Models;
public sealed class UserRequest { public string Id { get; set; } = ""; public string Name { get; set; } = ""; public string? Email { get; set; } }
public sealed class ScanRequest { public string UserId { get; set; } = ""; public string Url { get; set; } = ""; public string Result { get; set; } = ""; public string? SourceApp { get; set; } }
public sealed class ReportRequest { public string UserId { get; set; } = ""; public string Url { get; set; } = ""; public string Reason { get; set; } = ""; }
