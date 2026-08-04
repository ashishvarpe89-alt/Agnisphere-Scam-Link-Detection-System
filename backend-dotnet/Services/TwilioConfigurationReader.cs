namespace Agnispere.Backend.Services;

public static class TwilioConfigurationReader
{
    private static readonly string[] RequiredKeys =
    [
        "TWILIO_ACCOUNT_SID",
        "TWILIO_AUTH_TOKEN",
        "TWILIO_STUDIO_FLOW_SID",
        "TWILIO_CALLER_NUMBER"
    ];

    public static TwilioConfiguration Read(IConfiguration configuration)
    {
        var values = new Dictionary<string, string>
        {
            ["TWILIO_ACCOUNT_SID"] = ReadValue(configuration, "TWILIO_ACCOUNT_SID", "Twilio:AccountSid"),
            ["TWILIO_AUTH_TOKEN"] = ReadValue(configuration, "TWILIO_AUTH_TOKEN", "Twilio:AuthToken"),
            ["TWILIO_STUDIO_FLOW_SID"] = ReadValue(configuration, "TWILIO_STUDIO_FLOW_SID", "Twilio:StudioFlowSid"),
            ["TWILIO_CALLER_NUMBER"] = ReadValue(configuration, "TWILIO_CALLER_NUMBER", "Twilio:CallerNumber")
        };

        var missing = RequiredKeys
            .Where(key => IsMissing(values[key]))
            .ToArray();

        return new TwilioConfiguration
        {
            AccountSid = values["TWILIO_ACCOUNT_SID"],
            AuthToken = values["TWILIO_AUTH_TOKEN"],
            StudioFlowSid = values["TWILIO_STUDIO_FLOW_SID"],
            CallerNumber = values["TWILIO_CALLER_NUMBER"],
            MissingKeys = missing
        };
    }

    private static string ReadValue(IConfiguration configuration, string environmentKey, string configKey)
    {
        return configuration[environmentKey] ?? configuration[configKey] ?? "";
    }

    private static bool IsMissing(string value)
    {
        return string.IsNullOrWhiteSpace(value)
            || value.Contains("REPLACE_WITH", StringComparison.OrdinalIgnoreCase)
            || value.Contains("your_", StringComparison.OrdinalIgnoreCase);
    }
}
