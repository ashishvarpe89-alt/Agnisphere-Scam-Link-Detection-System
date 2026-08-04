using System.Text.Json.Serialization;

namespace Agnispere.Backend.Models;

public sealed class CallExecutionResult
{
    public required string Name { get; init; }
    public required string Phone { get; init; }

    [JsonPropertyName("execution_sid")]
    public string? ExecutionSid { get; init; }

    public string? Status { get; init; }
    public string? Error { get; init; }
}
