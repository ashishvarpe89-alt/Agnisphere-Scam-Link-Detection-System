namespace Agnispere.Backend.Models;

public sealed class ScanRecordRequest
{
    public string UserId { get; set; } = "";
    public string Url { get; set; } = "";
    public string Result { get; set; } = "";
    public string? SourceApp { get; set; }
    public string? SenderName { get; set; }
}
