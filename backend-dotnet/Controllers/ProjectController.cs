using Agnispere.Backend.Data;
using Agnispere.Backend.Models;
using Microsoft.AspNetCore.Mvc;
namespace Agnispere.Backend.Controllers;
[ApiController, Route("api")]
public sealed class ProjectController : ControllerBase
{
    private readonly ProjectRepository repository;
    public ProjectController(ProjectRepository repository) => this.repository = repository;
    [HttpPost("users")] public async Task<IActionResult> UpsertUser(UserRequest request, CancellationToken token) { if(string.IsNullOrWhiteSpace(request.Id)||string.IsNullOrWhiteSpace(request.Name)) return BadRequest(new {ok=false,error="User id and name are required."}); await repository.SaveUser(request,token); return Ok(new {ok=true}); }
    [HttpPost("scans")] public async Task<IActionResult> Scan(ScanRequest request, CancellationToken token) { if(string.IsNullOrWhiteSpace(request.UserId)||string.IsNullOrWhiteSpace(request.Url)) return BadRequest(new {ok=false,error="User id and URL are required."}); await repository.SaveScan(request,token); return Ok(new {ok=true}); }
    [HttpPost("reports")] public async Task<IActionResult> Report(ReportRequest request, CancellationToken token) { if(string.IsNullOrWhiteSpace(request.UserId)||string.IsNullOrWhiteSpace(request.Url)) return BadRequest(new {ok=false,error="User id and URL are required."}); await repository.SaveReport(request,token); return Ok(new {ok=true}); }
}

