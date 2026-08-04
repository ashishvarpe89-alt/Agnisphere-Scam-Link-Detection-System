using System.Text.Json.Serialization;

namespace Agnispere.Backend.Models;

public sealed class EmergencyCallRequest
{
    public List<EmergencyContactRequest>? Contacts { get; set; }

    [JsonPropertyName("message_text")]
    public string? MessageText { get; set; }

    [JsonPropertyName("user_id")]
    public string? UserId { get; set; }

    [JsonPropertyName("user_name")]
    public string? UserName { get; set; }
}
