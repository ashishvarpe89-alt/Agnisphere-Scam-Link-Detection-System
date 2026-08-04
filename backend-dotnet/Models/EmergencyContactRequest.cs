using System.Text.Json.Serialization;

namespace Agnispere.Backend.Models;

public sealed class EmergencyContactRequest
{
    public string? Name { get; set; }
    public string? Phone { get; set; }
    public string? Number { get; set; }
}
