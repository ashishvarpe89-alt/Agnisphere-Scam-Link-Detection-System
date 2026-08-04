using System.Text.Json.Serialization;

namespace Agnispere.Backend.Models;

public sealed class EmergencyCallResponse
{
    public required bool Ok { get; init; }
    public string? Error { get; init; }

    [JsonPropertyName("campaign_id")]
    public string? CampaignId { get; init; }

    [JsonPropertyName("flow_sid")]
    public string? FlowSid { get; init; }

    [JsonPropertyName("requested_contacts")]
    public int RequestedContacts { get; init; }

    [JsonPropertyName("valid_contacts")]
    public int ValidContacts { get; init; }

    [JsonPropertyName("started_calls")]
    public int StartedCalls { get; init; }

    [JsonPropertyName("failed_calls")]
    public int FailedCalls { get; init; }

    public IReadOnlyList<CallExecutionResult> Executions { get; init; } = [];
    public IReadOnlyList<CallExecutionResult> Failures { get; init; } = [];
    [JsonPropertyName("missingEnv")]
    public IReadOnlyList<string> MissingEnv { get; init; } = [];
}
