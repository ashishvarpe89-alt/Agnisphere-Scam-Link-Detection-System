CREATE DATABASE AgnispereBlockingSystem;
GO

USE AgnispereBlockingSystem;
GO

CREATE TABLE dbo.EmergencyCampaigns
(
    Id INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_EmergencyCampaigns PRIMARY KEY,
    CampaignCode NVARCHAR(80) NOT NULL CONSTRAINT UQ_EmergencyCampaigns_CampaignCode UNIQUE,
    UserId NVARCHAR(120) NOT NULL,
    UserName NVARCHAR(200) NOT NULL,
    MessageText NVARCHAR(MAX) NOT NULL,
    RequestedContacts INT NOT NULL,
    ValidContacts INT NOT NULL,
    CreatedAtUtc DATETIME2(0) NOT NULL
);
GO

CREATE TABLE dbo.EmergencyCallAttempts
(
    Id INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_EmergencyCallAttempts PRIMARY KEY,
    CampaignId INT NOT NULL,
    ContactName NVARCHAR(200) NOT NULL,
    PhoneNumber NVARCHAR(30) NOT NULL,
    ExecutionSid NVARCHAR(80) NULL,
    Status NVARCHAR(40) NULL,
    ErrorMessage NVARCHAR(MAX) NULL,
    CreatedAtUtc DATETIME2(0) NOT NULL,
    CONSTRAINT FK_EmergencyCallAttempts_EmergencyCampaigns
        FOREIGN KEY (CampaignId) REFERENCES dbo.EmergencyCampaigns(Id)
);
GO

CREATE INDEX IX_EmergencyCallAttempts_CampaignId
ON dbo.EmergencyCallAttempts(CampaignId);
GO

CREATE TABLE dbo.Users
(
    Id NVARCHAR(120) NOT NULL CONSTRAINT PK_Users PRIMARY KEY,
    Name NVARCHAR(200) NOT NULL,
    Email NVARCHAR(320) NULL,
    AccountType NVARCHAR(40) NOT NULL,
    CreatedAtUtc DATETIME2(0) NOT NULL,
    LastLoginAtUtc DATETIME2(0) NOT NULL
);
GO

CREATE TABLE dbo.ScanRecords
(
    Id INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ScanRecords PRIMARY KEY,
    UserId NVARCHAR(120) NOT NULL,
    Url NVARCHAR(2048) NOT NULL,
    Result NVARCHAR(40) NOT NULL,
    SourceApp NVARCHAR(200) NULL,
    SenderName NVARCHAR(200) NULL,
    CreatedAtUtc DATETIME2(0) NOT NULL,
    CONSTRAINT FK_ScanRecords_Users FOREIGN KEY (UserId) REFERENCES dbo.Users(Id)
);
GO

CREATE TABLE dbo.ReportRecords
(
    Id INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ReportRecords PRIMARY KEY,
    UserId NVARCHAR(120) NOT NULL,
    Url NVARCHAR(2048) NOT NULL,
    Reason NVARCHAR(1000) NOT NULL,
    CreatedAtUtc DATETIME2(0) NOT NULL,
    CONSTRAINT FK_ReportRecords_Users FOREIGN KEY (UserId) REFERENCES dbo.Users(Id)
);
GO
