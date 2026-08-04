namespace Agnispere.Backend.Models;

public sealed class ReportRecordRequest
{
    public string UserId { get; set; } = "";
    public string Url { get; set; } = "";
    public string Reason { get; set; } = "";
}
