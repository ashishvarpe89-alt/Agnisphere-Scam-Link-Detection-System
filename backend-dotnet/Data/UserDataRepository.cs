using Agnispere.Backend.Models;
using Microsoft.Data.SqlClient;
using System.Data;

namespace Agnispere.Backend.Data;

public sealed class UserDataRepository
{
    private readonly SqlConnectionFactory _connectionFactory;
    public UserDataRepository(SqlConnectionFactory connectionFactory) => _connectionFactory = connectionFactory;

    public async Task UpsertUserAsync(UserUpsertRequest request, CancellationToken cancellationToken)
    {
        const string sql = """
            MERGE Users AS target
            USING (SELECT @Id AS Id) AS source ON target.Id = source.Id
            WHEN MATCHED THEN UPDATE SET Name=@Name, Email=@Email, AccountType=@AccountType, LastLoginAtUtc=SYSUTCDATETIME()
            WHEN NOT MATCHED THEN INSERT (Id,Name,Email,AccountType,CreatedAtUtc,LastLoginAtUtc)
            VALUES (@Id,@Name,@Email,@AccountType,SYSUTCDATETIME(),SYSUTCDATETIME());
            """;
        await using var connection = _connectionFactory.CreateConnection();
        await using var command = new SqlCommand(sql, connection);
        command.Parameters.Add("@Id", SqlDbType.NVarChar, 120).Value = request.Id;
        command.Parameters.Add("@Name", SqlDbType.NVarChar, 200).Value = request.Name;
        command.Parameters.Add("@Email", SqlDbType.NVarChar, 320).Value = (object?)request.Email ?? DBNull.Value;
        command.Parameters.Add("@AccountType", SqlDbType.NVarChar, 40).Value = request.AccountType;
        await connection.OpenAsync(cancellationToken);
        await command.ExecuteNonQueryAsync(cancellationToken);
    }

    public async Task CreateScanAsync(ScanRecordRequest request, CancellationToken cancellationToken)
    {
        const string sql = "INSERT INTO ScanRecords (UserId,Url,Result,SourceApp,SenderName,CreatedAtUtc) VALUES (@UserId,@Url,@Result,@SourceApp,@SenderName,SYSUTCDATETIME());";
        await using var connection = _connectionFactory.CreateConnection();
        await using var command = new SqlCommand(sql, connection);
        AddScanParameters(command, request);
        await connection.OpenAsync(cancellationToken);
        await command.ExecuteNonQueryAsync(cancellationToken);
    }

    public async Task CreateReportAsync(ReportRecordRequest request, CancellationToken cancellationToken)
    {
        const string sql = "INSERT INTO ReportRecords (UserId,Url,Reason,CreatedAtUtc) VALUES (@UserId,@Url,@Reason,SYSUTCDATETIME());";
        await using var connection = _connectionFactory.CreateConnection();
        await using var command = new SqlCommand(sql, connection);
        command.Parameters.Add("@UserId", SqlDbType.NVarChar, 120).Value = request.UserId;
        command.Parameters.Add("@Url", SqlDbType.NVarChar, 2048).Value = request.Url;
        command.Parameters.Add("@Reason", SqlDbType.NVarChar, 1000).Value = request.Reason;
        await connection.OpenAsync(cancellationToken);
        await command.ExecuteNonQueryAsync(cancellationToken);
    }

    private static void AddScanParameters(SqlCommand command, ScanRecordRequest request)
    {
        command.Parameters.Add("@UserId", SqlDbType.NVarChar, 120).Value = request.UserId;
        command.Parameters.Add("@Url", SqlDbType.NVarChar, 2048).Value = request.Url;
        command.Parameters.Add("@Result", SqlDbType.NVarChar, 40).Value = request.Result;
        command.Parameters.Add("@SourceApp", SqlDbType.NVarChar, 200).Value = (object?)request.SourceApp ?? DBNull.Value;
        command.Parameters.Add("@SenderName", SqlDbType.NVarChar, 200).Value = (object?)request.SenderName ?? DBNull.Value;
    }
}
