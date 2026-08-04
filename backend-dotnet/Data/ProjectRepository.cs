using Agnispere.Backend.Models;
using Microsoft.Data.SqlClient;
using System.Data;

namespace Agnispere.Backend.Data;

public sealed class ProjectRepository
{
    private readonly SqlConnectionFactory factory;
    public ProjectRepository(SqlConnectionFactory factory) => this.factory = factory;
    public async Task<bool> CanConnect(CancellationToken token)
    { try { await using var c = factory.Create(); await c.OpenAsync(token); return true; } catch { return false; } }
    public async Task SaveUser(UserRequest request, CancellationToken token)
    { const string sql = "MERGE Users AS t USING (SELECT @Id Id) AS s ON t.Id=s.Id WHEN MATCHED THEN UPDATE SET Name=@Name,Email=@Email,LastLoginAtUtc=SYSUTCDATETIME() WHEN NOT MATCHED THEN INSERT(Id,Name,Email,CreatedAtUtc,LastLoginAtUtc) VALUES(@Id,@Name,@Email,SYSUTCDATETIME(),SYSUTCDATETIME());"; await using var c=factory.Create(); await using var cmd=new SqlCommand(sql,c); cmd.Parameters.Add("@Id",SqlDbType.NVarChar,120).Value=request.Id; cmd.Parameters.Add("@Name",SqlDbType.NVarChar,200).Value=request.Name; cmd.Parameters.Add("@Email",SqlDbType.NVarChar,320).Value=(object?)request.Email??DBNull.Value; await c.OpenAsync(token); await cmd.ExecuteNonQueryAsync(token); }
    public async Task SaveScan(ScanRequest request, CancellationToken token)
    { const string sql="INSERT INTO ScanRecords(UserId,Url,Result,SourceApp,CreatedAtUtc) VALUES(@UserId,@Url,@Result,@SourceApp,SYSUTCDATETIME());"; await using var c=factory.Create(); await using var cmd=new SqlCommand(sql,c); cmd.Parameters.Add("@UserId",SqlDbType.NVarChar,120).Value=request.UserId; cmd.Parameters.Add("@Url",SqlDbType.NVarChar,2048).Value=request.Url; cmd.Parameters.Add("@Result",SqlDbType.NVarChar,40).Value=request.Result; cmd.Parameters.Add("@SourceApp",SqlDbType.NVarChar,200).Value=(object?)request.SourceApp??DBNull.Value; await c.OpenAsync(token); await cmd.ExecuteNonQueryAsync(token); }
    public async Task SaveReport(ReportRequest request, CancellationToken token)
    { const string sql="INSERT INTO ReportRecords(UserId,Url,Reason,CreatedAtUtc) VALUES(@UserId,@Url,@Reason,SYSUTCDATETIME());"; await using var c=factory.Create(); await using var cmd=new SqlCommand(sql,c); cmd.Parameters.Add("@UserId",SqlDbType.NVarChar,120).Value=request.UserId; cmd.Parameters.Add("@Url",SqlDbType.NVarChar,2048).Value=request.Url; cmd.Parameters.Add("@Reason",SqlDbType.NVarChar,1000).Value=request.Reason; await c.OpenAsync(token); await cmd.ExecuteNonQueryAsync(token); }
}
