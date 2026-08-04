using Agnispere.Backend.Models;
using Microsoft.Data.SqlClient;
using System.Data;

namespace Agnispere.Backend.Data;

public sealed class EmergencyCampaignRepository
{
    private readonly SqlConnectionFactory _connectionFactory;

    public EmergencyCampaignRepository(SqlConnectionFactory connectionFactory)
    {
        _connectionFactory = connectionFactory;
    }

    public async Task<bool> CanConnectAsync(CancellationToken cancellationToken)
    {
        try
        {
            await using var connection = _connectionFactory.CreateConnection();
            await connection.OpenAsync(cancellationToken);
            return true;
        }
        catch
        {
            return false;
        }
    }

    public async Task<int> CreateCampaignAsync(
        string campaignCode,
        string userId,
        string userName,
        string messageText,
        int requestedContacts,
        int validContacts,
        CancellationToken cancellationToken)
    {
        const string sql = """
            INSERT INTO EmergencyCampaigns
                (CampaignCode, UserId, UserName, MessageText, RequestedContacts, ValidContacts, CreatedAtUtc)
            OUTPUT INSERTED.Id
            VALUES
                (@CampaignCode, @UserId, @UserName, @MessageText, @RequestedContacts, @ValidContacts, SYSUTCDATETIME());
            """;

        await using var connection = _connectionFactory.CreateConnection();
        await using var command = new SqlCommand(sql, connection);
        command.Parameters.Add("@CampaignCode", SqlDbType.NVarChar, 80).Value = campaignCode;
        command.Parameters.Add("@UserId", SqlDbType.NVarChar, 120).Value = userId;
        command.Parameters.Add("@UserName", SqlDbType.NVarChar, 200).Value = userName;
        command.Parameters.Add("@MessageText", SqlDbType.NVarChar, -1).Value = messageText;
        command.Parameters.Add("@RequestedContacts", SqlDbType.Int).Value = requestedContacts;
        command.Parameters.Add("@ValidContacts", SqlDbType.Int).Value = validContacts;

        await connection.OpenAsync(cancellationToken);
        var result = await command.ExecuteScalarAsync(cancellationToken);
        return Convert.ToInt32(result);
    }

    public async Task SaveCallResultsAsync(
        int campaignId,
        IEnumerable<CallExecutionResult> executions,
        IEnumerable<CallExecutionResult> failures,
        CancellationToken cancellationToken)
    {
        const string sql = """
            INSERT INTO EmergencyCallAttempts
                (CampaignId, ContactName, PhoneNumber, ExecutionSid, Status, ErrorMessage, CreatedAtUtc)
            VALUES
                (@CampaignId, @ContactName, @PhoneNumber, @ExecutionSid, @Status, @ErrorMessage, SYSUTCDATETIME());
            """;

        await using var connection = _connectionFactory.CreateConnection();
        await connection.OpenAsync(cancellationToken);

        foreach (var result in executions.Concat(failures))
        {
            await using var command = new SqlCommand(sql, connection);
            command.Parameters.Add("@CampaignId", SqlDbType.Int).Value = campaignId;
            command.Parameters.Add("@ContactName", SqlDbType.NVarChar, 200).Value = result.Name;
            command.Parameters.Add("@PhoneNumber", SqlDbType.NVarChar, 30).Value = result.Phone;
            command.Parameters.Add("@ExecutionSid", SqlDbType.NVarChar, 80).Value = (object?)result.ExecutionSid ?? DBNull.Value;
            command.Parameters.Add("@Status", SqlDbType.NVarChar, 40).Value = (object?)result.Status ?? DBNull.Value;
            command.Parameters.Add("@ErrorMessage", SqlDbType.NVarChar, -1).Value = (object?)result.Error ?? DBNull.Value;
            await command.ExecuteNonQueryAsync(cancellationToken);
        }
    }
}
