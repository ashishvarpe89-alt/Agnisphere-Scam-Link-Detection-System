using System.Text.Json.Serialization;

namespace Agnispere.Backend.Models;

public sealed class HealthResponse
{
    public required bool Ok { get; init; }
    public required string Service { get; init; }
    [JsonPropertyName("missingEnv")]
    public IReadOnlyList<string> MissingEnv { get; init; } = [];
    [JsonPropertyName("databaseOk")]
    public bool DatabaseOk { get; init; }
}
